package com.aerodynamics4mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
//? >=1.21.11 {
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
//?} else {
/*import net.minecraft.client.renderer.RenderType;
*///?}
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

public final class WindMesh {
    private WindMesh() {}

    public static RenderType layer(String texture, boolean transparent) {
        var id = Identifier.fromNamespaceAndPath("minecraft", "textures/block/" + texture + ".png");
        //? >=1.21.11 {
        return transparent ? RenderTypes.entityTranslucent(id) : RenderTypes.entityCutoutNoCull(id);
        //?} else {
        /*return transparent ? RenderType.entityTranslucent(id) : RenderType.entityCutoutNoCull(id);
        *///?}
    }

    public static void quad(PoseStack.Pose pose, VertexConsumer out, int light, int color, Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
        vertex(pose, out, light, color, a, 0, 0);
        vertex(pose, out, light, color, b, 0, 1);
        vertex(pose, out, light, color, c, 1, 1);
        vertex(pose, out, light, color, d, 1, 0);
    }

    public static void vertex(PoseStack.Pose pose, VertexConsumer out, int light, int color, Vec3 p, float u, float v) {
        out.addVertex(pose, (float) p.x, (float) p.y, (float) p.z)
                .setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(pose, 0, 1, 0);
    }

    public static int shade(int color, double factor) {
        int r = (int) Math.clamp(((color >> 16) & 255) * factor, 0, 255);
        int g = (int) Math.clamp(((color >> 8) & 255) * factor, 0, 255);
        int b = (int) Math.clamp((color & 255) * factor, 0, 255);
        return 0xff000000 | r << 16 | g << 8 | b;
    }
}
