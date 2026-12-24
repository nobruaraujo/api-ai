package com.nobru.api_ai.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nobru.api_ai.api.repository.BarberRepository;
import com.nobru.api_ai.api.repository.BookingRepository;
import com.nobru.api_ai.api.repository.ScheduleRepository;
import com.nobru.api_ai.api.repository.ServiceTypeRepository;
import com.nobru.api_ai.auth.repository.BusinessRepository;
import com.nobru.api_ai.auth.repository.MembershipRepository;
import com.nobru.api_ai.auth.repository.RefreshTokenRepository;
import com.nobru.api_ai.auth.repository.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestDataFactory.class)
public abstract class AbstractIntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected TestDataFactory testData;

    @Autowired
    protected BusinessRepository businessRepository;

    @Autowired
    protected UserAccountRepository userAccountRepository;

    @Autowired
    protected MembershipRepository membershipRepository;

    @Autowired
    protected RefreshTokenRepository refreshTokenRepository;

    @Autowired
    protected BarberRepository barberRepository;

    @Autowired
    protected BookingRepository bookingRepository;

    @Autowired
    protected ScheduleRepository scheduleRepository;

    @Autowired
    protected ServiceTypeRepository serviceTypeRepository;

    @BeforeEach
    void resetDatabase() {
        bookingRepository.deleteAll();
        scheduleRepository.deleteAll();
        serviceTypeRepository.deleteAll();
        barberRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        membershipRepository.deleteAll();
        userAccountRepository.deleteAll();
        businessRepository.deleteAll();
    }

    protected MvcResult login(String email, String password) throws Exception {
        String body = objectMapper.writeValueAsString(new LoginBody(email, password));
        return mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
    }

    protected String accessTokenOf(MvcResult result) throws Exception {
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }

    protected String bearer(String email, String password) throws Exception {
        return "Bearer " + accessTokenOf(login(email, password));
    }

    public record LoginBody(String email, String password) {
    }
}
