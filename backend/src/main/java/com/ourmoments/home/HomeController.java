package com.ourmoments.home;

import com.ourmoments.anniversary.AnniversaryService;
import com.ourmoments.common.error.ApiException;
import com.ourmoments.common.security.CurrentUser;
import com.ourmoments.couple.CoupleService;
import com.ourmoments.highlight.HighlightService;
import com.ourmoments.photo.PhotoService;
import java.time.LocalDate;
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
    private final PhotoService photoService;
    private final HighlightService highlightService;

    public HomeController(
            CurrentUser currentUser,
            CoupleService coupleService,
            AnniversaryService anniversaryService,
            PhotoService photoService,
            HighlightService highlightService) {
        this.currentUser = currentUser;
        this.coupleService = coupleService;
        this.anniversaryService = anniversaryService;
        this.photoService = photoService;
        this.highlightService = highlightService;
    }

    @GetMapping
    public HomeResponse home() {
        try {
            CoupleService.CoupleResponse couple = coupleService.current(currentUser);
            List<AnniversaryService.UpcomingResponse> upcoming = anniversaryService.upcoming(currentUser, 1);
            LocalDate today = photoService.today(coupleService.requireCouple(currentUser));
            return new HomeResponse(
                    couple,
                    upcoming.isEmpty() ? null : upcoming.get(0),
                    photoService.recent(currentUser, 12),
                    highlightService.month(currentUser, today.getYear(), today.getMonthValue()),
                    highlightService.today(currentUser),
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
            List<PhotoService.PhotoCard> recentPhotos,
            HighlightService.MonthStats monthStats,
            List<HighlightService.PickCard> picks,
            Object nextRecap) {
    }
}
