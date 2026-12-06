package com.ourmoments.highlight;

import com.ourmoments.common.security.CurrentUser;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class HighlightController {

    private final CurrentUser currentUser;
    private final HighlightService highlights;

    public HighlightController(CurrentUser currentUser, HighlightService highlights) {
        this.currentUser = currentUser;
        this.highlights = highlights;
    }

    @GetMapping("/highlights/{year}/{month}")
    public HighlightService.MonthStats month(@PathVariable int year, @PathVariable int month) {
        return highlights.month(currentUser, year, month);
    }

    @PutMapping("/highlights/{year}/{month}/cover")
    public HighlightService.MonthStats cover(
            @PathVariable int year, @PathVariable int month, @RequestBody CoverRequest request) {
        return highlights.pin(currentUser, year, month, request.photoId());
    }

    @GetMapping("/picks/today")
    public List<HighlightService.PickCard> today() {
        return highlights.today(currentUser);
    }

    public record CoverRequest(UUID photoId) {
    }
}
