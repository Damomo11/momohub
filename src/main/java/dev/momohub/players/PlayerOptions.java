package dev.momohub.players;

import java.util.EnumSet;
import java.util.Set;

public final class PlayerOptions {
    public static final int MIN_LABEL_SCALE = 50, MAX_LABEL_SCALE = 200;
    public enum Slot { HEAD, CHEST, LEGS, FEET, OFF_HAND, MAIN_HAND }
    public enum Detail { DISTANCE, HEALTH, ARMOR, HANDS, LATENCY, MODE }

    public boolean hideId;
    public boolean showInfo = true;
    public int labelScale = 100;
    public int backgroundTransparency = 70;
    public Set<Slot> hidden = EnumSet.noneOf(Slot.class);
    public Set<Detail> details = EnumSet.of(Detail.HEALTH, Detail.ARMOR, Detail.HANDS, Detail.LATENCY, Detail.MODE);
    public boolean showAll;

    public void normalize() {
        labelScale = Math.clamp(labelScale, MIN_LABEL_SCALE, MAX_LABEL_SCALE);
        backgroundTransparency = Math.clamp(backgroundTransparency, 0, 100);
        hidden = valid(hidden, Slot.class);
        details = valid(details, Detail.class);
    }

    private static <E extends Enum<E>> Set<E> valid(Set<E> values, Class<E> type) {
        var result = EnumSet.noneOf(type);
        if (values != null) for (E value : values) if (value != null) result.add(value);
        return result;
    }

    public boolean showDetails(boolean targeted) {
        return showInfo && !details.isEmpty() && (showAll || targeted);
    }

    public boolean hideHand(boolean main) {
        return hidden.contains(main ? Slot.MAIN_HAND : Slot.OFF_HAND);
    }

    public void setDetail(Detail detail, boolean on) {
        if (on) details.add(detail);
        else details.remove(detail);
    }
}
