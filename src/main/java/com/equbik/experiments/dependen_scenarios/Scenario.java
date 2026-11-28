package com.equbik.experiments.dependen_scenarios;

import lombok.AllArgsConstructor;
import lombok.Data;

@AllArgsConstructor
@Data
public class Scenario {

    private String name;
    private Dependencies dependencies;

    @AllArgsConstructor
    @Data
    public static class Dependencies {
        private String name;
        private String dependsOn;
    }

}
