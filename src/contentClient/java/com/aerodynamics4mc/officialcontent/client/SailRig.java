package com.aerodynamics4mc.officialcontent.client;

import com.aerodynamics4mc.client.WindMesh;
import com.aerodynamics4mc.vehicle.SailboatEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Immutable per-frame sail geometry inputs. +Z points to the bow, +X to port. */
record SailRig(float time, float boom, float hoist, float fill, double along, double across, boolean onboard) {
    private static final int SPAR = 0xff94532c, BRASS = 0xffffbc54, ROPE = 0xff57402b;
    private static final int CREAM = 0xfffff4d9, RED = 0xffcb3930, BLUE = 0xff186575;
    private static final double MAST = 0.73, FOOT = 1.79, LENGTH = 1.94;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    static SailRig snapshot(SailboatEntity boat, float partial) {
        var mc = Minecraft.getInstance();
        boolean onboard = mc.options.getCameraType().isFirstPerson()
                && mc.getCameraEntity() != null && mc.getCameraEntity().getVehicle() == boat;
        return new SailRig(boat.tickCount + partial, boat.boom(partial), boat.hoist(partial), boat.fill(partial),
                boat.air().along(), boat.air().across(), onboard);
    }

    void draw(PoseStack.Pose pose, VertexConsumer out, int light) {
        var mesh = new Mesh(pose, out, light);
        // Leave the sight line under the boom clear for both seats.
        if (!onboard) {
            mesh.rod(mast(0.19), mast(FOOT), 0.065, SPAR);
            mesh.rod(mast(0.42), mast(0.64), 0.086, BRASS);
            for (int side : new int[]{-1, 1}) {
                mesh.rod(new Vec3(side * 0.57, 0.49, 0.24), mast(3.41), 0.012, ROPE);
            }
        }
        for (int side : new int[]{-1, 1}) {
            mesh.rod(new Vec3(side * 0.571, 0.466, -0.88), new Vec3(side * 0.571, 0.466, 0.88), 0.064, BLUE);
            mesh.rod(new Vec3(side * 0.571, 0.53, -0.88), new Vec3(side * 0.571, 0.53, 0.88), 0.022, BRASS);
        }
        mesh.rod(new Vec3(0, -0.16, -1.07), new Vec3(0, 0.51, -1.07), 0.079, BLUE);
        mesh.rod(new Vec3(0, 0.51, -1.07), new Vec3(0, 0.54, -0.65), 0.036, SPAR);
        mesh.rod(mast(FOOT), mast(3.92), 0.052, SPAR);
        mesh.rod(mast(3.89), mast(4.0), 0.069, BRASS);
        mesh.rod(mast(FOOT - 0.07), mast(FOOT + 0.09), 0.076, BRASS);
        Vec3 clew = new Vec3(Math.sin(Math.toRadians(boom)), 0, -Math.cos(Math.toRadians(boom)));
        mesh.rod(mast(FOOT), mast(FOOT).add(clew.scale(LENGTH + 0.09)), 0.044, SPAR);
        sail(mesh, clew);
        pennant(mesh);
    }

    private static Vec3 mast(double height) {
        return new Vec3(0, height, MAST);
    }

    private void sail(Mesh mesh, Vec3 clew) {
        double side = Math.copySign(1, boom);
        Vec3 normal = new Vec3(-clew.z * side, 0, clew.x * side);
        // The head travels up the mast while the foot stays seized to the boom.
        double head = FOOT + 0.09 + 1.43 * hoist;
        Vec3 peak = mast(head + 0.26 * hoist).add(clew.scale(0.84));
        mesh.rod(mast(head), peak, 0.033, SPAR);
        mesh.rod(peak, mast(3.62), 0.012, ROPE);
        if (hoist < 0.25) {
            Vec3 start = mast(FOOT + 0.075);
            mesh.rod(start, start.add(clew.scale(LENGTH)), 0.075, CREAM);
            for (double t : new double[]{0.18, 0.48, 0.84}) {
                mesh.rod(start.add(clew.scale(LENGTH * t)), start.add(clew.scale(LENGTH * t + 0.07)), 0.084, RED);
            }
        }
        if (hoist < 0.025) return;

        // Shared seams hold the corners. The leech flutters most when the sheet is slack.
        int cols = 12, rows = 14;
        Vec3[] edge = new Vec3[cols + 1];
        for (int j = 0; j <= rows; j++) {
            double v = (double) j / rows;
            double width = LENGTH - (LENGTH - 0.84) * v + 0.09 * Math.sin(Math.PI * v);
            double free = Math.sin(Math.PI * v) * hoist;
            double flutter = Math.sin(time * 0.57 - v * 6) * free * (0.072 - fill * 0.055);
            Vec3 prev = null;
            for (int i = 0; i <= cols; i++) {
                double u = (double) i / cols;
                double bulge = Math.sin(Math.PI * u) * free * fill * 0.33 + flutter * u * u;
                double y = FOOT + 0.035 + (head - FOOT - 0.035 + 0.26 * u * hoist) * v;
                Vec3 point = mast(y).add(clew.scale(width * u)).add(normal.scale(bulge));
                if (i > 0 && j > 0) {
                    int tint = j == 3 || j == 4 || j == 14 ? RED : j == 1 ? BLUE : CREAM;
                    double shade = 0.98 + fill * 0.14 * Math.cos(Math.PI * u) - (i % 3 == 0 ? 0.045 : 0);
                    mesh.quad(WindMesh.shade(tint, shade), prev, edge[i - 1], point, edge[i]);
                }
                prev = edge[i];
                edge[i] = point;
            }
        }
    }

    private void pennant(Mesh mesh) {
        double speed = Math.hypot(along, across);
        Vec3 dir = speed < 0.02 ? new Vec3(0, 0, -1) : new Vec3(across / speed, 0, along / speed);
        double tension = Math.tanh(speed * 2.0);
        Vec3 normal = new Vec3(-dir.z, 0, dir.x);
        Vec3 a = mast(3.88), b = mast(3.58);
        for (int i = 1; i <= 9; i++) {
            double u = i / 9.0;
            double wave = u * 0.087 * tension * Math.sin(time * 0.37 - u * 6.5);
            Vec3 p = mast(3.73 - u * (0.42 - 0.40 * tension)).add(dir.scale(u * (0.28 + 0.62 * tension)))
                    .add(normal.scale(wave));
            Vec3 width = UP.scale(0.15 - u * 0.107).add(normal.scale((1 - tension) * u * 0.08));
            Vec3 top = p.add(width), bottom = p.subtract(width);
            mesh.quad(i == 3 ? CREAM : BRASS, a, b, bottom, top);
            a = top;
            b = bottom;
        }
    }

    private record Mesh(PoseStack.Pose pose, VertexConsumer out, int light) {
        void quad(int color, Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
            WindMesh.quad(pose, out, light, color, a, b, c, d);
        }

        void rod(Vec3 a, Vec3 b, double r, int color) {
            Vec3 axis = b.subtract(a).normalize();
            Vec3 x = axis.cross(Math.abs(axis.y) < 0.95 ? UP : new Vec3(0, 0, 1)).normalize().scale(r);
            Vec3 z = axis.cross(x);
            Vec3 p = x.add(z), q = x.subtract(z);
            int dark = WindMesh.shade(color, 0.73);
            quad(color, a.add(p), a.add(q), b.add(q), b.add(p));
            quad(color, a.subtract(p), a.subtract(q), b.subtract(q), b.subtract(p));
            quad(dark, a.add(p), a.subtract(q), b.subtract(q), b.add(p));
            quad(dark, a.subtract(p), a.add(q), b.add(q), b.subtract(p));
            quad(color, b.add(p), b.add(q), b.subtract(p), b.subtract(q));
            quad(dark, a.add(p), a.add(q), a.subtract(p), a.subtract(q));
        }
    }
}
