package com.equbik.experiments.dependen_scenarios;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Data
class ScenarioDependency {
    private Scenario parent;
    private Scenario child;

    public Scenario getParent() {
        return parent;
    }

    public Scenario getChild() {
        return child;
    }
}
