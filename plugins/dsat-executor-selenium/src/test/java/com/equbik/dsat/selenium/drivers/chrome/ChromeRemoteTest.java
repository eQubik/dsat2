package com.equbik.dsat.selenium.drivers.chrome;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChromeRemoteTest {

    @Test
    void thePortWithItsSeparatorIsAppendedAsIs() {
        assertEquals("http://selenium:4444/wd/hub", ChromeRemote.hubUrl("http://selenium", ":4444/wd/hub"));
        assertEquals("http://selenium/wd/hub", ChromeRemote.hubUrl("http://selenium", "/wd/hub"));
    }

    @Test
    void thePortWithoutASeparatorGetsOne() {
        assertEquals("http://selenium:4444", ChromeRemote.hubUrl("http://selenium", "4444"));
        assertEquals("http://selenium:4444/wd/hub", ChromeRemote.hubUrl("http://selenium", "4444/wd/hub"));
    }

    @Test
    void aTrailingSlashOfTheHostIsNotDoubled() {
        assertEquals("http://selenium:4444", ChromeRemote.hubUrl("http://selenium/", "4444"));
    }

    @Test
    void aHostWithoutASchemeIsHttp() {
        assertEquals("http://grid:4444", ChromeRemote.hubUrl("grid", " 4444 "));
        assertEquals("https://grid:4444", ChromeRemote.hubUrl("https://grid", "4444"));
    }

}
