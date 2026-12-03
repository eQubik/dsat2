package com.equbik.dsat.core.plugins;

import com.equbik.dsat.DsatException;
import com.equbik.dsat.api.ApiVersion;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ApiCompatibilityTest {

    @Test
    void whileZeroXTheMajorAndMinorVersionMustBeTheSame() {
        assertTrue(ApiCompatibility.isCompatible("0.2.0", "0.2.0"));
        assertTrue(ApiCompatibility.isCompatible("0.2.7", "0.2.0"));
        assertTrue(ApiCompatibility.isCompatible("0.2", "0.2.3"));
        assertTrue(ApiCompatibility.isCompatible("0.2.0-SNAPSHOT", "0.2.0"));
        assertFalse(ApiCompatibility.isCompatible("0.1.0", "0.2.0"));
        assertFalse(ApiCompatibility.isCompatible("0.3.0", "0.2.0"));
        assertFalse(ApiCompatibility.isCompatible("1.2.0", "0.2.0"));
    }

    @Test
    void fromOneZeroTheMajorVersionIsEnough() {
        assertTrue(ApiCompatibility.isCompatible("1.0.0", "1.4.2"));
        assertTrue(ApiCompatibility.isCompatible("1.9.0", "1.0.0"));
        assertFalse(ApiCompatibility.isCompatible("2.0.0", "1.4.2"));
        assertFalse(ApiCompatibility.isCompatible("0.9.0", "1.0.0"));
    }

    @Test
    void whatTheHostAcceptsIsDescribedForMessages() {
        assertEquals("0.2.x", ApiCompatibility.accepted("0.2.0"));
        assertEquals("1.x", ApiCompatibility.accepted("1.4.2"));
    }

    @Test
    void aVersionThatIsNotOneIsRejected() {
        assertThrows(DsatException.class, () -> ApiCompatibility.isCompatible("latest", "0.2.0"));
        assertThrows(DsatException.class, () -> ApiCompatibility.isCompatible("", "0.2.0"));
        assertThrows(DsatException.class, () -> ApiCompatibility.isCompatible(null, "0.2.0"));
    }

    @Test
    void theRunningApiVersionIsFilteredIntoTheJar() {
        assertTrue(ApiVersion.CURRENT.matches("\\d+\\.\\d+.*"), ApiVersion.CURRENT);
        assertTrue(ApiCompatibility.isCompatible(ApiVersion.CURRENT, ApiVersion.CURRENT));
    }

}
