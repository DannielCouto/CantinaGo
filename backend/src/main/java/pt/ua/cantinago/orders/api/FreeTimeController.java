package pt.ua.cantinago.orders.api;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.cantinago.orders.FreeTimeService;
import pt.ua.cantinago.orders.domain.WeeklySlot;

/** US5.2: the courier's weekly free time. */
@RestController
@RequestMapping("/api/couriers/me/free-time")
@PreAuthorize("hasRole('COURIER')")
public class FreeTimeController {

    private final FreeTimeService freeTime;

    public FreeTimeController(FreeTimeService freeTime) {
        this.freeTime = freeTime;
    }

    public record SlotDto(@NotNull DayOfWeek day, @NotNull @JsonFormat(pattern = "HH:mm") LocalTime start,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime end) {

        static SlotDto from(WeeklySlot s) {
            return new SlotDto(s.day(), s.start(), s.end());
        }

        WeeklySlot toSlot() {
            return new WeeklySlot(day, start, end);
        }
    }

    public record WeekRequest(@NotNull @Size(max = WeeklySlot.MAX_PER_WEEK) List<@Valid @NotNull SlotDto> slots) {}

    @GetMapping
    public List<SlotDto> mine(@AuthenticationPrincipal Jwt jwt) {
        return freeTime.mine(courierId(jwt)).stream().map(SlotDto::from).toList();
    }

    /** Replaces the whole week; overlapping or invalid slots are a 400. */
    @PutMapping
    public List<SlotDto> replace(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody WeekRequest req) {
        List<WeeklySlot> week = req.slots().stream().map(SlotDto::toSlot).toList();
        return freeTime.replace(courierId(jwt), week).stream().map(SlotDto::from).toList();
    }

    private static long courierId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
