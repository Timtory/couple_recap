package com.ourmoments.recap;

import java.time.LocalDate;

public class RecapLockedException extends RuntimeException {

    private final LocalDate publishOn;

    public RecapLockedException(LocalDate publishOn) {
        super("아직 공개되지 않은 리캡입니다.");
        this.publishOn = publishOn;
    }

    public LocalDate getPublishOn() {
        return publishOn;
    }
}
