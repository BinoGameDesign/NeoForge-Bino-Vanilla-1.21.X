package com.bino.binoscinema.client.cam;

import com.bino.binoscinema.CinemaConfig;
import net.minecraft.client.Minecraft;

public final class CinemaApiImpl {
    private CinemaApiImpl() {}

    public static boolean riseThen(Runnable teleport) {
        Minecraft mc = Minecraft.getInstance();
        if (!CinemaConfig.teleportCam() || mc.player == null || !CineCam.start(new RiseShot(teleport))) {
            teleport.run();
            return false;
        }
        return true;
    }
}
