package dev.momohub.crossbow;

public final class CrossbowOptions {
    public boolean refill;
    public int amount=64;
    public void normalize() { amount=Math.clamp(amount,1,64); }
}
