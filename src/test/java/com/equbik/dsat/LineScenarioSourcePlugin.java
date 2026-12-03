package com.equbik.dsat;

import com.equbik.dsat.api.InlineElement;
import com.equbik.dsat.api.InputRef;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.dsat.api.ScenarioSourcePlugin;
import com.equbik.dsat.api.SourceInfo;
import com.equbik.dsat.api.StepDefinition;
import com.equbik.dsat.api.StepItem;
import com.equbik.framework.models.element_model.Element;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * A throw-away scenario format that lives only in tests, to prove that a new format is added without touching
 * core (step 6 "done when"):
 * <pre>
 * scenario &lt;name&gt; &lt;executor&gt;
 * step &lt;step name&gt;
 * &lt;ActionName&gt; &lt;marker&gt;
 * </pre>
 **/
public class LineScenarioSourcePlugin implements ScenarioSourcePlugin {

    @Override
    public String type() {
        return "lines";
    }

    @Override
    public boolean supports(InputRef input) {
        return input.location().endsWith(".lines");
    }

    @Override
    public List<ScenarioDefinition> load(InputRef input) {
        try {
            String name = null;
            String executor = null;
            List<StepDefinition> steps = new ArrayList<>();
            String step = null;
            List<StepItem> items = new ArrayList<>();
            for (String line : Files.readAllLines(Path.of(input.location()))) {
                String[] words = line.trim().split("\\s+");
                if (line.isBlank()) {
                    continue;
                }
                if (words[0].equals("scenario")) {
                    name = words[1];
                    executor = words.length > 2 ? words[2] : null;
                } else if (words[0].equals("step")) {
                    if (step != null) {
                        steps.add(new StepDefinition(step, items, null));
                    }
                    step = words[1];
                    items = new ArrayList<>();
                } else {
                    items.add(new InlineElement(new Element(null, name, step, words[0] + items.size(), words[1],
                            words[0], "", "", null)));
                }
            }
            steps.add(new StepDefinition(step, items, null));
            return List.of(new ScenarioDefinition(name, null, new com.equbik.dsat.api.ExecutorRef(executor), null,
                    steps, null, null, null, new SourceInfo(input.location(), 1)));
        } catch (IOException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

}
