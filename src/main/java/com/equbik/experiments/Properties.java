package com.equbik.experiments;

import lombok.AllArgsConstructor;
import lombok.Data;

@AllArgsConstructor
@Data
public class Properties {

    private final String defaultHighlightColor;
    private final int lowerLimitHighlightBorder;
    private final int upperLimitHighlightBorder;
    private final int defaultHighlightBorder;
    private final Long defaultSleepTime;

}
