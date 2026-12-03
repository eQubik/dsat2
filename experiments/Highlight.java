package com.equbik.experiments;

import lombok.Data;

import java.awt.*;

@Data
public class Highlight {

    private final String color;
    private final int border;

    public Highlight() {
        this.color = provideColor("null");
        this.border = provideBorder(0);
    }

    public Highlight(String color, int border) {
        this.color = provideColor(color);
        this.border = provideBorder(border);
    }

    public Highlight(String color) {
        this.color = provideColor(color);
        this.border = provideBorder(0);
    }

    public Highlight(int border) {
        this.color = provideColor("null");
        this.border = provideBorder(border);
    }

    public Highlight(String color, Properties property) {
        this.color = provideColor(color, property);
        this.border = provideBorder(property.getDefaultHighlightBorder(), property);
    }

    public Highlight(int border, Properties property) {
        this.color = provideColor(property.getDefaultHighlightColor(), property);
        this.border = provideBorder(border, property);
    }

    public Highlight(String color, int border, Properties property) {
        this.color = provideColor(color, property);
        this.border = provideBorder(border, property);
    }

    public Highlight(Properties property) {
        this.color = provideColor(property.getDefaultHighlightColor());
        this.border = provideBorder(property.getDefaultHighlightBorder());
    }

    private String provideColor(String color) {
        try {
            Color.class.getField(color.toLowerCase());
            return color;
        } catch (Exception e) {
            return "black";
        }
    }

    private String provideColor(String color, Properties property) {
        try {
            Color.class.getField(color.toLowerCase());
            return color;
        } catch (Exception e) {
            return property.getDefaultHighlightColor();
        }
    }

    private int provideBorder(int border) {
        if (border < 1 || border > 10) return 0;
        else return border;
    }

    private int provideBorder(int border, Properties property) {
        if (border < property.getLowerLimitHighlightBorder() || border > property.getUpperLimitHighlightBorder())
            return property.getDefaultHighlightBorder();
        else return border;
    }

}
