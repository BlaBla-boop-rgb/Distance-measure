package de.streckenmesser;

import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

/**
 * Streckenmesser – misst die Strecke zwischen zwei Punkten.
 *
 * /strecke start          Startpunkt = Block, auf dem du stehst
 * /strecke start block    Startpunkt = Block, den du anschaust
 * /strecke ende           Endpunkt = Block, auf dem du stehst -> Ergebnis
 * /strecke ende block     Endpunkt = Block, den du anschaust -> Ergebnis
 * /strecke                Zwischenstand vom Start bis zu deiner Position
 * /strecke reset          Messung löschen
 */
public class Streckenmesser implements ClientModInitializer {

    private static BlockPos start = null;

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(literal("strecke")
                .executes(Streckenmesser::zwischenstand)
                .then(literal("start")
                    .executes(ctx -> setzeStart(ctx, false))
                    .then(literal("block").executes(ctx -> setzeStart(ctx, true))))
                .then(literal("ende")
                    .executes(ctx -> setzeEnde(ctx, false))
                    .then(literal("block").executes(ctx -> setzeEnde(ctx, true))))
                .then(literal("reset").executes(Streckenmesser::reset))
                .then(literal("hilfe").executes(Streckenmesser::hilfe))
            )
        );
    }

    /** Position: Block unter den Füßen oder der angeschaute Block. */
    private static BlockPos position(FabricClientCommandSource src, boolean angeschaut) {
        if (angeschaut) {
            HitResult hit = src.getClient().hitResult;
            if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
                return bhr.getBlockPos();
            }
            return null;
        }
        // Block, in dem die Füße stehen -> eins tiefer ist der Boden.
        // Für die Länge ist das egal, wir nehmen die Fußposition.
        return src.getPlayer().blockPosition();
    }

    private static int setzeStart(CommandContext<FabricClientCommandSource> ctx, boolean angeschaut) {
        FabricClientCommandSource src = ctx.getSource();
        BlockPos pos = position(src, angeschaut);
        if (pos == null) {
            src.sendError(Component.literal("Du schaust keinen Block an."));
            return 0;
        }
        start = pos.immutable();
        src.sendFeedback(prefix()
            .append(Component.literal("Startpunkt gesetzt: ").withStyle(ChatFormatting.GRAY))
            .append(Component.literal(koord(start)).withStyle(ChatFormatting.WHITE))
            .append(Component.literal("\nLauf jetzt zum Ende und tippe ").withStyle(ChatFormatting.GRAY))
            .append(Component.literal("/strecke ende").withStyle(ChatFormatting.YELLOW)));
        return 1;
    }

    private static int setzeEnde(CommandContext<FabricClientCommandSource> ctx, boolean angeschaut) {
        FabricClientCommandSource src = ctx.getSource();
        if (start == null) {
            src.sendError(Component.literal("Erst einen Startpunkt setzen: /strecke start"));
            return 0;
        }
        BlockPos ende = position(src, angeschaut);
        if (ende == null) {
            src.sendError(Component.literal("Du schaust keinen Block an."));
            return 0;
        }
        ergebnis(src, start, ende.immutable(), "Ergebnis");
        return 1;
    }

    private static int zwischenstand(CommandContext<FabricClientCommandSource> ctx) {
        FabricClientCommandSource src = ctx.getSource();
        if (start == null) {
            return hilfe(ctx);
        }
        ergebnis(src, start, src.getPlayer().blockPosition(), "Zwischenstand");
        return 1;
    }

    private static int reset(CommandContext<FabricClientCommandSource> ctx) {
        start = null;
        ctx.getSource().sendFeedback(prefix()
            .append(Component.literal("Messung gelöscht.").withStyle(ChatFormatting.GRAY)));
        return 1;
    }

    private static int hilfe(CommandContext<FabricClientCommandSource> ctx) {
        ctx.getSource().sendFeedback(prefix()
            .append(Component.literal("So misst du eine Strecke:\n").withStyle(ChatFormatting.GRAY))
            .append(Component.literal("/strecke start").withStyle(ChatFormatting.YELLOW))
            .append(Component.literal(" – an den Anfang stellen\n").withStyle(ChatFormatting.GRAY))
            .append(Component.literal("/strecke ende").withStyle(ChatFormatting.YELLOW))
            .append(Component.literal(" – ans Ende stellen\n").withStyle(ChatFormatting.GRAY))
            .append(Component.literal("/strecke").withStyle(ChatFormatting.YELLOW))
            .append(Component.literal(" – Zwischenstand\n").withStyle(ChatFormatting.GRAY))
            .append(Component.literal("Mit \"block\" dahinter (z. B. /strecke start block) zählt der Block, den du anschaust.").withStyle(ChatFormatting.DARK_GRAY)));
        return 1;
    }

    private static void ergebnis(FabricClientCommandSource src, BlockPos a, BlockPos b, String titel) {
        int dx = Math.abs(b.getX() - a.getX());
        int dy = Math.abs(b.getY() - a.getY());
        int dz = Math.abs(b.getZ() - a.getZ());

        // Länge in Blöcken, Start- und Endblock mitgezählt (wie beim Abzählen im Tunnel)
        int laengeBloecke = Math.max(dx, Math.max(dy, dz)) + 1;
        // Luftlinie zwischen den Blockmitten
        double luftlinie = Math.sqrt((double) dx * dx + (double) dy * dy + (double) dz * dz);
        // Weg, wenn man nur gerade (ohne Diagonalen) laufen kann
        int laufweg = dx + dy + dz;

        MutableComponent msg = prefix()
            .append(Component.literal(titel + "\n").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
            .append(Component.literal("Länge: ").withStyle(ChatFormatting.GRAY))
            .append(Component.literal(laengeBloecke + " Blöcke").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD))
            .append(Component.literal(" (Start- und Endblock mitgezählt)\n").withStyle(ChatFormatting.DARK_GRAY))
            .append(Component.literal("Luftlinie: ").withStyle(ChatFormatting.GRAY))
            .append(Component.literal(String.format("%.1f", luftlinie) + " Blöcke\n").withStyle(ChatFormatting.WHITE));

        // Bei schrägen / abknickenden Tunneln ist der Laufweg interessant
        int achsen = (dx > 0 ? 1 : 0) + (dy > 0 ? 1 : 0) + (dz > 0 ? 1 : 0);
        if (achsen > 1) {
            msg.append(Component.literal("Laufweg ohne Diagonalen: ").withStyle(ChatFormatting.GRAY))
               .append(Component.literal(laufweg + " Blöcke\n").withStyle(ChatFormatting.WHITE));
        }

        msg.append(Component.literal("X: " + dx + "  Y: " + dy + "  Z: " + dz + "\n").withStyle(ChatFormatting.AQUA))
           .append(Component.literal(koord(a) + "  →  " + koord(b)).withStyle(ChatFormatting.DARK_GRAY));

        src.sendFeedback(msg);
    }

    private static String koord(BlockPos p) {
        return p.getX() + " " + p.getY() + " " + p.getZ();
    }

    private static MutableComponent prefix() {
        return Component.literal("[Strecke] ").withStyle(ChatFormatting.DARK_AQUA);
    }
}
