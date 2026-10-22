package dev.splitchat.gui;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

/** A 150x20 slider over [min, max] that writes straight into an edited config copy. */
final class ConfigSlider extends AbstractSliderButton {
    static final int WIDTH = 150;

    private final Component label;
    private final double min, max;
    private final DoubleFunction<String> format;
    private final DoubleConsumer set;

    ConfigSlider(int x, int y, Component label, double min, double max, double value, DoubleFunction<String> format, DoubleConsumer set) {
        super(x, y, WIDTH, 20, Component.empty(), (Math.clamp(value, min, max) - min) / (max - min));
        this.label = label;
        this.min = min;
        this.max = max;
        this.format = format;
        this.set = set;
        updateMessage();
    }

    private double actual() {
        return min + value * (max - min);
    }

    @Override
    protected void updateMessage() {
        setMessage(Component.translatable("options.generic_value", label, format.apply(actual())));
    }

    @Override
    protected void applyValue() {
        set.accept(actual());
    }
}
