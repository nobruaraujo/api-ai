package com.nobru.api_ai.api;

import com.nobru.api_ai.api.domain.Barber;
import com.nobru.api_ai.api.domain.Booking;
import com.nobru.api_ai.api.domain.ServiceType;
import com.nobru.api_ai.auth.domain.Business;
import com.nobru.api_ai.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TenantIsolationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "correct-horse-battery";
    private static final String EMAIL_A = "owner@a.test";
    private static final String EMAIL_B = "owner@b.test";

    private Business businessA;
    private Business businessB;

    @BeforeEach
    void setUp() {
        businessA = testData.business("Barbearia A");
        businessB = testData.business("Barbearia B");
        testData.owner(businessA, EMAIL_A, PASSWORD);
        testData.owner(businessB, EMAIL_B, PASSWORD);
    }

    @Test
    void getBarberWithoutTokenReturns401() throws Exception {
        Barber barber = barberRepository.save(new Barber(businessA.getId(), "JOAO"));

        mockMvc.perform(get("/api/barbers/{id}", barber.getId()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void getBarberWithOwnerTokenReturns200() throws Exception {
        Barber barber = barberRepository.save(new Barber(businessA.getId(), "JOAO"));

        mockMvc.perform(get("/api/barbers/{id}", barber.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(EMAIL_A, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("JOAO"))
                .andExpect(jsonPath("$.businessId").value(businessA.getId()));
    }

    @Test
    void barberOfAnotherBusinessReturns404() throws Exception {
        Barber barberOfB = barberRepository.save(new Barber(businessB.getId(), "PEDRO"));

        mockMvc.perform(get("/api/barbers/{id}", barberOfB.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(EMAIL_A, PASSWORD)))
                .andExpect(status().isNotFound());
    }

    @Test
    void bookingOfAnotherBusinessReturns404() throws Exception {
        Barber barberOfB = barberRepository.save(new Barber(businessB.getId(), "PEDRO"));
        ServiceType serviceOfB = serviceTypeRepository.save(
                new ServiceType(businessB.getId(), "Corte", new BigDecimal("40.00")));
        Booking bookingOfB = bookingRepository.save(new Booking(
                businessB.getId(), barberOfB.getId(), LocalDate.now().plusDays(1), LocalTime.of(10, 0), serviceOfB));

        mockMvc.perform(get("/api/bookings/{id}", bookingOfB.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(EMAIL_A, PASSWORD)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/bookings/{id}", bookingOfB.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(EMAIL_B, PASSWORD)))
                .andExpect(status().isOk());
    }

    @Test
    void schedulesOfAnotherBusinessBarberReturn404() throws Exception {
        Barber barberOfB = barberRepository.save(new Barber(businessB.getId(), "PEDRO"));

        mockMvc.perform(get("/api/schedules/barbers/{id}", barberOfB.getId())
                        .param("date", LocalDate.now().plusDays(1).toString())
                        .header(HttpHeaders.AUTHORIZATION, bearer(EMAIL_A, PASSWORD)))
                .andExpect(status().isNotFound());
    }

    @Test
    void createdBarberIsScopedToTheTokenBusinessEvenIfBodyTriesToOverride() throws Exception {
        mockMvc.perform(post("/api/barbers")
                        .header(HttpHeaders.AUTHORIZATION, bearer(EMAIL_A, PASSWORD))
                        .contentType("application/json")
                        .content("{\"name\":\"Carlos\",\"businessId\":" + businessB.getId() + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.businessId").value(businessA.getId()));

        assertThat(barberRepository.existsByBusinessIdAndName(businessA.getId(), "CARLOS")).isTrue();
        assertThat(barberRepository.existsByBusinessIdAndName(businessB.getId(), "CARLOS")).isFalse();
    }

    @Test
    void duplicateBarberNameInTheSameBusinessConflicts() throws Exception {
        String token = bearer(EMAIL_A, PASSWORD);

        createBarber(token, "Joao").andExpect(status().isCreated());
        createBarber(token, "joao").andExpect(status().isConflict());
    }

    @Test
    void sameBarberNameInDifferentBusinessesIsAllowed() throws Exception {
        createBarber(bearer(EMAIL_A, PASSWORD), "Joao").andExpect(status().isCreated());
        createBarber(bearer(EMAIL_B, PASSWORD), "Joao").andExpect(status().isCreated());

        assertThat(barberRepository.findAllByBusinessIdOrderByNameAsc(businessA.getId())).hasSize(1);
        assertThat(barberRepository.findAllByBusinessIdOrderByNameAsc(businessB.getId())).hasSize(1);
    }

    private org.springframework.test.web.servlet.ResultActions createBarber(String token, String name) throws Exception {
        return mockMvc.perform(post("/api/barbers")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType("application/json")
                .content(objectMapper.writeValueAsString(new NameBody(name))));
    }

    private record NameBody(String name) {
    }
}
