package com.nobru.api_ai.api;

import com.nobru.api_ai.api.domain.Barber;
import com.nobru.api_ai.api.domain.Booking;
import com.nobru.api_ai.api.domain.ServiceType;
import com.nobru.api_ai.auth.domain.Business;
import com.nobru.api_ai.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ValidationAndErrorsTest extends AbstractIntegrationTest {

    private static final String EMAIL = "owner@a.test";
    private static final String PASSWORD = "correct-horse-battery";
    private static final LocalDate TOMORROW = LocalDate.now().plusDays(1);

    private Business business;
    private String token;
    private Barber barber;
    private ServiceType corte;

    @BeforeEach
    void setUp() throws Exception {
        business = testData.business("Barbearia A");
        testData.owner(business, EMAIL, PASSWORD);
        token = bearer(EMAIL, PASSWORD);
        barber = barberRepository.save(new Barber(business.getId(), "JOAO"));
        corte = serviceTypeRepository.save(new ServiceType(business.getId(), "Corte", new BigDecimal("40.00")));
    }

    // ---- @Valid on request bodies -------------------------------------------------------

    @Test
    void bookingWithMissingFieldsIsRejectedWith400() throws Exception {
        postJson("/api/bookings", "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("Bad Request"))
                .andExpect(jsonPath("$.message", containsString("O campo 'barberId' é obrigatório")))
                .andExpect(jsonPath("$.message", containsString("O campo 'date' é obrigatório")))
                .andExpect(jsonPath("$.message", containsString("O campo 'time' é obrigatório")))
                .andExpect(jsonPath("$.message", containsString("O campo 'serviceTypeId' é obrigatório")));

        assertThat(bookingRepository.count()).isZero();
    }

    @Test
    void serviceWithoutPriceOrWithNegativePriceIsRejected() throws Exception {
        postJson("/api/barbershop-services", "{\"name\":\"Corte\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("O campo 'price' é obrigatório"));

        postJson("/api/barbershop-services", "{\"name\":\"Corte\",\"price\":-1}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("O campo 'price' não pode ser negativo"));

        postJson("/api/barbershop-services", "{\"name\":\"\",\"price\":10}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("O campo 'name' é obrigatório"));

        assertThat(serviceTypeRepository.count()).isEqualTo(1);
    }

    @Test
    void scheduleWithoutDateOrSlotsIsRejectedWith400() throws Exception {
        postJson("/api/schedules/barbers/" + barber.getId(), "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("O campo 'date' é obrigatório")))
                .andExpect(jsonPath("$.message", containsString("O campo 'slots' é obrigatório")));

        postJson("/api/schedules/barbers/" + barber.getId(), "{\"date\":\"" + TOMORROW + "\",\"slots\":[]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("O campo 'slots' é obrigatório"));

        assertThat(scheduleRepository.count()).isZero();
    }

    @Test
    void missingRequiredQueryParameterReturns400() throws Exception {
        mockMvc.perform(get("/api/schedules/barbers/{id}", barber.getId()).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("O parâmetro 'date' é obrigatório"));
    }

    // ---- former 500s ---------------------------------------------------------------------

    @Test
    void bookingOnADayWithoutScheduleReturns404InsteadOf500() throws Exception {
        postJson("/api/bookings", booking("10:00:00"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", containsString("não possui agenda")));
    }

    @Test
    void duplicateScheduleForTheSameDayReturns409InsteadOf500() throws Exception {
        createSchedule().andExpect(status().isOk());
        createSchedule()
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value("Conflict"));
    }

    @Test
    void bookingASlotTwiceReturns409() throws Exception {
        createSchedule().andExpect(status().isOk());

        postJson("/api/bookings", booking("10:00:00")).andExpect(status().isCreated());
        postJson("/api/bookings", booking("10:00:00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Horário não disponível"));
    }

    @Test
    void concurrentBookingHittingTheUniqueConstraintReturns409InsteadOf500() throws Exception {
        createSchedule().andExpect(status().isOk());
        // Simulates a parallel request that already stored the booking while the slot still looks free.
        bookingRepository.save(new Booking(business.getId(), barber.getId(), TOMORROW, LocalTime.of(10, 0), corte));

        postJson("/api/bookings", booking("10:00:00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Horário não disponível"));

        assertThat(bookingRepository.count()).isEqualTo(1);
        // The slot was not left booked by the failed attempt.
        mockMvc.perform(get("/api/schedules/barbers/{id}", barber.getId())
                        .param("date", TOMORROW.toString())
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.availableTimes[0]").value("10:00:00"));
    }

    @Test
    void unknownTimeSlotReturns404() throws Exception {
        createSchedule().andExpect(status().isOk());
        postJson("/api/bookings", booking("23:00:00"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Horário não encontrado"));
    }

    private ResultActions createSchedule() throws Exception {
        return postJson("/api/schedules/barbers/" + barber.getId(),
                "{\"date\":\"" + TOMORROW + "\",\"slots\":[\"10:00:00\",\"10:30:00\"]}");
    }

    private String booking(String time) {
        return "{\"barberId\":" + barber.getId() + ",\"date\":\"" + TOMORROW + "\",\"time\":\"" + time
                + "\",\"serviceTypeId\":" + corte.getId() + "}";
    }

    private ResultActions postJson(String path, String body) throws Exception {
        return mockMvc.perform(post(path)
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType("application/json")
                .content(body));
    }
}
