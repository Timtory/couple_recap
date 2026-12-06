package com.ourmoments.home;

import com.ourmoments.anniversary.AnniversaryService;
import com.ourmoments.common.error.ApiException;
import com.ourmoments.common.security.CurrentUser;
import com.ourmoments.couple.CoupleService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/home")
public class HomeController {

    private final CurrentUser currentUser;
    private final CoupleService coupleService;
    private final AnniversaryService anniversaryService;

    public HomeController(CurrentUser currentUser, CoupleService coupleService, AnniversaryService anniversaryService) {
        this.currentUser = currentUser;
        this.coupleService = coupleService;
        this.anniversaryService = anniversaryService;
    }

    @GetMapping
    public HomeResponse home() {
        try {
            CoupleService.CoupleResponse couple = coupleService.current(currentUser);
            List<AnniversaryService.UpcomingResponse> upcoming = anniversaryService.upcoming(currentUser, 1);
            return new HomeResponse(
                    couple,
                    upcoming.isEmpty() ? null : upcoming.get(0),
                    List.of(),
                    null,
                    List.of(),
                    null);
        } catch (ApiException exception) {
            if ("NO_COUPLE".equals(exception.getCode())) {
                return new HomeResponse(null, null, List.of(), null, List.of(), null);
            }
            throw exception;
        }
    }

    public record HomeResponse(
            CoupleService.CoupleResponse couple,
            AnniversaryService.UpcomingResponse nextAnniversary,
            List<Object> recentPhotos,
            Object monthStats,
            List<Object> picks,
            Object nextRecap) {
    }
}
