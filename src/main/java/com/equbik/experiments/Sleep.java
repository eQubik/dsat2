package com.equbik.experiments;

import lombok.Data;

@Data
public class Sleep {

    private final Long sec;

    public Sleep(Long sec) {
        this.sec = provideSleep(sec);
    }

    public Sleep() {
        this.sec = 0L;
    }

    public Sleep(Long sec, Properties property) {
        this.sec = provideSleep(sec, property);
    }

    private Long provideSleep(Long sec) {
        if (sec > 0L) return sec;
        else return 0L;
    }

    private Long provideSleep(Long sec, Properties property) {
        if (sec > 0) return sec;
        else return property.getDefaultSleepTime();
    }

}
