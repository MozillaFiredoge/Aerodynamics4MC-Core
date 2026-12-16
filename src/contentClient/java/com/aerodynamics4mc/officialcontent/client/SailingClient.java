package com.aerodynamics4mc.officialcontent.client;

import com.aerodynamics4mc.vehicle.SailControl;
import com.aerodynamics4mc.vehicle.SailboatEntity;
import com.aerodynamics4mc.vehicle.SailingPhysics;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

import static com.aerodynamics4mc.vehicle.SailingPhysics.*;

/** Local helm controls and a bow-relative wind indicator. No HUD or inputs for passengers. */
public final class SailingClient {
    public static final KeyMapping SHEET_IN = key("sheet_in", GLFW.GLFW_KEY_Z);
    public static final KeyMapping EASE = key("ease", GLFW.GLFW_KEY_X);
    private static final int GOLD = 0xffffcf79, PAPER = 0xfffff5d8, SEA = 0xff8be3d5;
    private SailboatEntity helm;
    private boolean wasUp, wasDown;
    private int held, requested, hintTicks;
    private Component speed, sail, hint;

    private static KeyMapping key(String action, int code) {
        return new KeyMapping("key.aerodynamics4mc." + action, code,
                //? >=1.21.11 {
                KeyMapping.Category.GAMEPLAY
                //?} else {
                /*"key.categories.gameplay"
                *///?}
        );
    }

    public void clear() {
        helm = null;
        wasUp = wasDown = false;
        held = 0;
    }

    public void tick(Minecraft mc) {
        boolean pull = SHEET_IN.consumeClick() || SHEET_IN.isDown();
        boolean ease = EASE.consumeClick() || EASE.isDown();
        if (mc.player == null || !(mc.player.getVehicle() instanceof SailboatEntity boat)
                || boat.getControllingPassenger() != mc.player) {
            clear();
            return;
        }
        if (mc.isPaused()) return;
        if (helm != boat) {
            clear();
            helm = boat;
            hintTicks = 140;
        }
        boolean up = mc.screen == null && mc.options.keyUp.isDown();
        boolean down = mc.screen == null && mc.options.keyDown.isDown();
        int setting = boat.setting();
        if (down && !wasDown) {
            request(LOWERED);
        } else if (up && !wasUp && !down) {
            request(AUTO);
        } else if (mc.screen == null && pull != ease && !down && setting != LOWERED) {
            if (held == 0) requested = setting == AUTO ? (int) Math.round(boat.air().ideal()) : setting;
            if (held++ % 4 == 0) {
                int angle = Math.clamp(requested + (pull ? -5 : 5), CLOSE, OPEN);
                if (angle != requested || setting == AUTO) request(angle);
                requested = angle;
            }
        } else {
            held = 0;
        }
        wasUp = up;
        wasDown = down;
        if (hintTicks > 0) hintTicks--;
        speed = text("speed", String.format(Locale.ROOT, "%.1f", boat.speed()));
        sail = setting == LOWERED ? text("lowered") : text(setting == AUTO ? "auto" : "manual",
                Math.round(Math.abs(boat.boom(1))));
        if (setting == LOWERED) {
            hint = text("start", mc.options.keyUp.getTranslatedKeyMessage(),
                    mc.options.keyLeft.getTranslatedKeyMessage(), mc.options.keyRight.getTranslatedKeyMessage());
        } else if (boat.air().course() == Course.HEAD || boat.air().course() == Course.CALM) {
            hint = text(boat.air().course() == Course.HEAD ? "tack" : "row", mc.options.keyUp.getTranslatedKeyMessage());
        } else if (setting != AUTO) {
            hint = text("target", Math.round(boat.air().ideal()), mc.options.keyUp.getTranslatedKeyMessage());
        } else if (hintTicks > 0) {
            hint = text("keys", SHEET_IN.getTranslatedKeyMessage(), EASE.getTranslatedKeyMessage(),
                    mc.options.keyDown.getTranslatedKeyMessage());
        } else {
            hint = null;
        }
    }

    private void request(int setting) {
        hintTicks = 115;
        var msg = new SailControl(helm.getId(), (byte) setting);
        //? fabric {
        /*net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(msg);
        *///?} neoforge {
        //? >=1.21.11 {
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(msg);
        //?} else {
        /*net.neoforged.neoforge.network.PacketDistributor.sendToServer(msg);
        *///?}
        //?}
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("sailing.aerodynamics4mc." + key, args);
    }

    public void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (helm == null || mc.player == null || helm.getControllingPassenger() != mc.player
                || mc.screen != null || mc.options.hideGui || speed == null) return;
        var font = mc.font;
        var air = helm.air();
        Component course = text(air.course().name().toLowerCase(Locale.ROOT));
        int width = Math.max(font.width(course) + font.width(speed) + 12, font.width(sail) + 45);
        int right = 41 + width;
        g.fill(7, 7, right + 4, 38, 0xdb0c2230);
        g.fill(7, 7, 9, 38, GOLD);
        compass(g, 24, 22, air);
        g.drawString(font, course, 41, 12, GOLD, false);
        g.drawString(font, speed, right - font.width(speed), 12, PAPER, false);
        g.drawString(font, sail, 41, 25, SEA, false);
        if (helm.setting() != LOWERED) {
            int actual = right - 38 + Math.round(Math.abs(helm.boom(1)) * 38 / 90);
            int target = right - 38 + (int) Math.round(air.ideal() * 38 / 90);
            g.fill(right - 38, 28, right, 30, 0xff49636c);
            g.fill(right - 38, 28, actual, 30, SEA);
            g.fill(target - 2, 27, target + 3, 31, GOLD);
            g.fill(actual - 1, 26, actual + 1, 32, PAPER);
        }
        if (hint != null) {
            g.fill(7, 39, font.width(hint) + 16, 54, 0xb40c2230);
            g.drawString(font, hint, 12, 43, PAPER, false);
        }
    }

    private static void compass(GuiGraphics g, int x, int y, SailingPhysics.Air air) {
        // Bow is always up. Use the same true wind as the course label, independent of boat speed.
        for (int i = 0; i < 24; i++) {
            double a = Math.PI * i / 12;
            int u = x + (int) Math.round(11 * Math.cos(a));
            int v = y + (int) Math.round(11 * Math.sin(a));
            g.fill(u, v, u + 1, v + 1, i % 6 == 0 ? PAPER : 0xff658997);
        }
        g.fill(x - 1, y - 12, x + 2, y - 10, GOLD);
        double speed = Math.hypot(air.windAcross(), air.windAlong());
        if (air.course() == Course.CALM) {
            g.fill(x - 1, y - 1, x + 2, y + 2, SEA);
            return;
        }
        double dx = -air.windAcross() / speed, dy = -air.windAlong() / speed;
        for (int i = -7; i <= 7; i++) {
            int u = x + (int) Math.round(dx * i);
            int v = y + (int) Math.round(dy * i);
            g.fill(u, v, u + 2, v + 2, SEA);
            if (i >= 3) {
                int du = (int) Math.round(dy * (7 - i) * 0.8);
                int dv = (int) Math.round(dx * (7 - i) * 0.8);
                g.fill(u - du, v + dv, u - du + 2, v + dv + 2, PAPER);
                g.fill(u + du, v - dv, u + du + 2, v - dv + 2, PAPER);
            }
        }
    }
}
