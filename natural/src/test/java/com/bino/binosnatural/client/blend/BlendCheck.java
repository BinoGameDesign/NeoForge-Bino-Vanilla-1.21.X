package com.bino.binosnatural.client.blend;

// Chamado pelo SelfCheck: cada desenho da transicao cobre perto de metade da beirada e nada no lado oposto.
public final class BlendCheck {
    public static void run() {
        for (int k = 0; k < 4; k++) for (int variant = 0; variant < 2; variant++) {
            boolean[] m = BlendSprites.mask(k, variant);
            int near = 0, far = 0;
            for (int i = 0; i < 16; i++) for (int d = 0; d < 6; d++) {
                if (d < 2 && m[at(k, d, i)]) near++;
                if (m[at(k, 15 - d, i)]) far++;
            }
            System.out.println("transicao " + k + "/" + variant + ": beirada " + near + "/32, lado oposto " + far);
            assert near >= 10 && near <= 24 && far == 0;
        }
    }

    private static int at(int k, int d, int i) {
        return switch (k) { case 0 -> i * 16 + d; case 1 -> i * 16 + 15 - d; case 2 -> d * 16 + i; default -> (15 - d) * 16 + i; };
    }
}
