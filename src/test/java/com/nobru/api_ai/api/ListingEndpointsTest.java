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

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ListingEndpointsTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "correct-horse-battery";
    private static final String EMAIL_A = "owner@a.test";
    private static final String EMAIL_B = "owner@b.test";
    private static final LocalDate DAY_1 = LocalDate.now().plusDays(1);
    private static final LocalDate DAY_2 = LocalDate.now().plusDays(2);

    private Business businessA;
    private Business businessB;
    private String tokenA;

    @BeforeEach
    void setUp() throws Exception {
        businessA = testData.business("Barbearia A");
        businessB = testData.business("Barbearia B");
        testData.owner(businessA, EMAIL_A, PASSWORD);
        testData.owner(businessB, EMAIL_B, PASSWORD);
        tokenA = bearer(EMAIL_A, PASSWORD);
    }

    @Test
    void listingsRequireToken() throws Exception {
        mockMvc.perform(get("/api/barbers")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/barbershop-services")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/bookings")).andExpect(status().isUnauthorized());
    }

    @Test
    void listBarbersReturnsOnlyTheTokenBusinessOrderedByName() throws Exception {
        barberRepository.save(new Barber(businessA.getId(), "ZECA"));
        barberRepository.save(new Barber(businessA.getId(), "ANDRE"));
        barberRepository.save(new Barber(businessB.getId(), "BRUNO"));

        mockMvc.perform(get("/api/barbers").header(HttpHeaders.AUTHORIZATION, tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", contains("ANDRE", "ZECA")));
    }

    @Test
    void listBarbersIsEmptyForANewBusiness() throws Exception {
        mockMvc.perform(get("/api/barbers").header(HttpHeaders.AUTHORIZATION, tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void listServicesReturnsOnlyTheTokenBusinessOrderedByName() throws Exception {
        serviceTypeRepository.save(new ServiceType(businessA.getId(), "Corte", new BigDecimal("40.00")));
        serviceTypeRepository.save(new ServiceType(businessA.getId(), "Barba", new BigDecimal("30.00")));
        serviceTypeRepository.save(new ServiceType(businessB.getId(), "Sobrancelha", new BigDecimal("15.00")));

        mockMvc.perform(get("/api/barbershop-services").header(HttpHeaders.AUTHORIZATION, tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", contains("Barba", "Corte")));
    }

    @Test
    void listBookingsSupportsBarberAndDateFiltersAndStaysScoped() throws Exception {
        Barber joao = barberRepository.save(new Barber(businessA.getId(), "JOAO"));
        Barber pedro = barberRepository.save(new Barber(businessA.getId(), "PEDRO"));
        Barber otherTenantBarber = barberRepository.save(new Barber(businessB.getId(), "JOAO"));
        ServiceType corteA = serviceTypeRepository.save(new ServiceType(businessA.getId(), "Corte", new BigDecimal("40.00")));
        ServiceType corteB = serviceTypeRepository.save(new ServiceType(businessB.getId(), "Corte", new BigDecimal("50.00")));

        Booking joaoDay2 = book(businessA, joao, DAY_2, 9, corteA);
        Booking pedroDay1Late = book(businessA, pedro, DAY_1, 15, corteA);
        Booking joaoDay1 = book(businessA, joao, DAY_1, 10, corteA);
        book(businessB, otherTenantBarber, DAY_1, 10, corteB);

        // No filter: every booking of A, by date then time.
        mockMvc.perform(get("/api/bookings").header(HttpHeaders.AUTHORIZATION, tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(
                        joaoDay1.getId().intValue(), pedroDay1Late.getId().intValue(), joaoDay2.getId().intValue())))
                .andExpect(jsonPath("$[0].barberId").value(joao.getId()))
                .andExpect(jsonPath("$[0].serviceType.name").value("Corte"))
                .andExpect(jsonPath("$[0].scheduledDateTime").value(DAY_1.atTime(10, 0).toString() + ":00"));

        mockMvc.perform(get("/api/bookings").param("barberId", joao.getId().toString())
                        .header(HttpHeaders.AUTHORIZATION, tokenA))
                .andExpect(jsonPath("$[*].id", contains(joaoDay1.getId().intValue(), joaoDay2.getId().intValue())));

        mockMvc.perform(get("/api/bookings").param("date", DAY_1.toString())
                        .header(HttpHeaders.AUTHORIZATION, tokenA))
                .andExpect(jsonPath("$[*].id", contains(joaoDay1.getId().intValue(), pedroDay1Late.getId().intValue())));

        mockMvc.perform(get("/api/bookings").param("barberId", pedro.getId().toString()).param("date", DAY_1.toString())
                        .header(HttpHeaders.AUTHORIZATION, tokenA))
                .andExpect(jsonPath("$[*].id", contains(pedroDay1Late.getId().intValue())));

        // Filtering by a barber of another business yields nothing (no leak, no error).
        mockMvc.perform(get("/api/bookings").param("barberId", otherTenantBarber.getId().toString())
                        .header(HttpHeaders.AUTHORIZATION, tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void invalidFilterFormatReturns400WithTheParameterName() throws Exception {
        mockMvc.perform(get("/api/bookings").param("date", "15/01/2027").header(HttpHeaders.AUTHORIZATION, tokenA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("O parâmetro 'date' foi informado incorretamente"));

        mockMvc.perform(get("/api/bookings").param("barberId", "abc").header(HttpHeaders.AUTHORIZATION, tokenA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("O parâmetro 'barberId' foi informado incorretamente"));
    }

    private Booking book(Business business, Barber barber, LocalDate date, int hour, ServiceType serviceType) {
        return bookingRepository.save(new Booking(business.getId(), barber.getId(), date, LocalTime.of(hour, 0), serviceType));
    }
}
