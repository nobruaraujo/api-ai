package com.nobru.api_ai.api.service;

import com.nobru.api_ai.api.domain.Barber;
import com.nobru.api_ai.api.domain.Booking;
import com.nobru.api_ai.api.domain.ServiceType;
import com.nobru.api_ai.api.domain.dto.BookingRequest;
import com.nobru.api_ai.api.domain.response.BookingResponse;
import com.nobru.api_ai.api.domain.schedule.Schedule;
import com.nobru.api_ai.api.domain.schedule.TimeSlot;
import com.nobru.api_ai.api.exception.BarberAvailabilityNotFoundException;
import com.nobru.api_ai.api.exception.BookingNotFoundException;
import com.nobru.api_ai.api.exception.TimeSlotUnavailableException;
import com.nobru.api_ai.api.mapper.BookingMapper;
import com.nobru.api_ai.api.repository.BookingRepository;
import com.nobru.api_ai.api.repository.ScheduleRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BookingService {

    private final BookingRepository bookingRepository;
    private final ScheduleRepository scheduleRepository;
    private final BarberService barberService;
    private final ServiceTypeService serviceTypeService;
    private final BookingMapper bookingMapper;

    @Transactional
    public BookingResponse createBooking(Long businessId, BookingRequest request) {
        Barber barber = barberService.getBarberById(businessId, request.barberId());
        ServiceType serviceType = serviceTypeService.getServiceById(businessId, request.serviceTypeId());

        Schedule schedule = scheduleRepository
                .findByBusinessIdAndBarberIdAndDate(businessId, barber.getId(), request.date())
                .orElseThrow(() -> new BarberAvailabilityNotFoundException(barber.getId(), request.date()));

        TimeSlot slot = schedule.getTimeSlots().stream()
                .filter(ts -> ts.getStartTime().equals(request.time()))
                .findFirst()
                .orElseThrow(() -> new TimeSlotUnavailableException("Horário não encontrado", HttpStatus.NOT_FOUND));

        if (!slot.isAvailable()) {
            throw new TimeSlotUnavailableException("Horário não disponível", HttpStatus.CONFLICT);
        }

        slot.book();
        scheduleRepository.save(schedule);

        Booking booking = Booking.builder()
                .businessId(businessId)
                .barberId(barber.getId())
                .date(request.date())
                .time(request.time())
                .serviceType(serviceType)
                .build();
        try {
            // Flush now so a concurrent booking of the same slot (uk_booking_barber_date_time)
            // fails here, as a 409, instead of at commit time as a 500.
            bookingRepository.saveAndFlush(booking);
        } catch (DataIntegrityViolationException e) {
            throw new TimeSlotUnavailableException("Horário não disponível", HttpStatus.CONFLICT);
        }
        return bookingMapper.toResponse(booking);
    }

    public BookingResponse getBookById(Long businessId, Long id) {
        Booking booking = bookingRepository.findByIdAndBusinessId(id, businessId)
                .orElseThrow(() -> new BookingNotFoundException(id));
        return bookingMapper.toResponse(booking);
    }

    /**
     * Bookings of the business, optionally filtered by barber and/or day, ordered by date and time.
     * A barber of another business simply yields an empty list.
     */
    public List<BookingResponse> listBookings(Long businessId, Long barberId, LocalDate date) {
        List<Booking> bookings;
        if (barberId != null && date != null) {
            bookings = bookingRepository.findAllByBusinessIdAndBarberIdAndDateOrderByTimeAsc(businessId, barberId, date);
        } else if (barberId != null) {
            bookings = bookingRepository.findAllByBusinessIdAndBarberIdOrderByDateAscTimeAsc(businessId, barberId);
        } else if (date != null) {
            bookings = bookingRepository.findAllByBusinessIdAndDateOrderByTimeAsc(businessId, date);
        } else {
            bookings = bookingRepository.findAllByBusinessIdOrderByDateAscTimeAsc(businessId);
        }
        return bookings.stream().map(bookingMapper::toResponse).toList();
    }
}
