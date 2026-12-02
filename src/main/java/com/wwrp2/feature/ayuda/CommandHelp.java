package com.wwrp2.feature.ayuda;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.CommandNode;
import com.wwrp2.Wwrp2;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Comando {@code /wwrp}: la ayuda de todos los comandos del mod.
 *
 * <p><b>Si añades o cambias un comando, añade o cambia aquí su línea en {@link #ENTRIES}.</b> Cada
 * línea dice qué nodos del comando real tiene que encontrar ({@code path}): si ese comando no
 * existe, o quien pide la ayuda no tiene permiso para usarlo (los de OP, por ejemplo), la línea no
 * sale. Así nadie ve comandos que no puede usar, ni líneas de comandos que se han quitado.</p>
 */
@Mod.EventBusSubscriber(modid = Wwrp2.MOD_ID)
public final class CommandHelp {

    /** Una línea de la ayuda. */
    private record Entry(String path, String usage, String description) {
        /** El comando raíz, que es por lo que se agrupa y filtra ({@code /wwrp ronda}). */
        String root() {
            return path.split(" ")[0];
        }
    }

    // Ordenadas por comando raíz; dentro de cada uno, de lo más usado a lo menos.
    private static final List<Entry> ENTRIES = List.of(
            new Entry("wwrp", "/wwrp [comando]",
                    "Esta ayuda. Con un comando, solo los suyos (p. ej. /wwrp ronda)."),

            // rondas
            new Entry("ronda estado", "/ronda estado",
                    "En qué fase está la ronda, cuánto lleva y cuánto le queda."),
            new Entry("ronda iniciar", "/ronda iniciar [preparación] [combate] [finalización] [grabar]",
                    "Empieza una ronda. Con duraciones (90, 1m30s, 10m; - para a mano), cada fase pasa sola. grabar: true o false para el replay (- - - false sin tiempos)."),
            new Entry("ronda siguiente", "/ronda siguiente", "Pasa a la fase siguiente de la ronda."),
            new Entry("ronda parar", "/ronda parar", "Corta la ronda en curso y vuelve a espera."),

            // logica-equipo
            new Entry("equipo numero", "/equipo numero", "Cuántos equipos hay, cómo se llaman y quién está en cada uno."),
            new Entry("equipo unirse", "/equipo unirse <nombre_equipo>", "Te mete en ese equipo. Solo entre rondas."),
            new Entry("equipo mover", "/equipo mover <jugador> <nombre_equipo>",
                    "Mueve a un jugador (o a varios, con @a) a un equipo, también durante la ronda."),
            new Entry("equipo crear", "/equipo crear <nombre_equipo>", "Crea un equipo. El nombre puede llevar espacios."),
            new Entry("equipo eliminar", "/equipo eliminar <nombre_equipo>",
                    "Elimina un equipo; su gente se queda sin equipo. Hay que escribirlo dos veces seguidas."),
            new Entry("equipo reset", "/equipo reset",
                    "Saca a todos de todos los equipos, sin eliminarlos. Hay que escribirlo dos veces seguidas."),

            // replay
            new Entry("replay zona", "/replay zona [esquina1] [esquina2]",
                    "Muestra la zona que se graba o la define (máximo 64 chunks por lado)."),
            new Entry("replay start", "/replay start | stop", "Graba la zona / para y guarda el replay."),
            new Entry("replay estado", "/replay estado",
                    "Qué se está grabando: tiempo, terreno, entidades y tamaño."),
            new Entry("replay ver", "/replay ver <archivo>",
                    "Ver un replay (fuera de ronda). Dentro: tecla J o /replay menu, pausa, velocidad, ir, seguir, salir..."),
            new Entry("replay marca", "/replay marca nueva | lista | editar | borrar",
                    "Marcadores de la grabación en curso."),
            new Entry("replay jugador", "/replay jugador start | stop [jugador]",
                    "Graba lo que ve un jugador concreto.")
    );

    private CommandHelp() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("wwrp")
                .executes(context -> show(context, null))
                .then(Commands.argument("comando", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(roots(), builder))
                        .executes(context -> show(context, StringArgumentType.getString(context, "comando")))));
    }

    private static int show(CommandContext<CommandSourceStack> context, String root) {
        CommandSourceStack source = context.getSource();
        CommandDispatcher<CommandSourceStack> dispatcher = source.getServer().getCommands().getDispatcher();
        String filter = root == null ? null : root.toLowerCase(Locale.ROOT).replace("/", "");

        List<Entry> visible = new ArrayList<>();
        for (Entry entry : ENTRIES) {
            if ((filter == null || entry.root().equals(filter)) && canUse(dispatcher, source, entry.path())) {
                visible.add(entry);
            }
        }
        if (visible.isEmpty()) {
            source.sendFailure(Component.literal(filter == null
                    ? "No hay comandos de wwrp-2 que puedas usar."
                    : "No hay ningún comando /" + filter + " de wwrp-2 que puedas usar. Escribe /wwrp para verlos todos."));
            return 0;
        }

        MutableComponent message = Component.literal("Comandos de wwrp-2").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        String currentRoot = null;
        for (Entry entry : visible) {
            if (!entry.root().equals(currentRoot)) {
                currentRoot = entry.root();
                message.append(Component.literal("\n/" + currentRoot).withStyle(ChatFormatting.YELLOW));
            }
            message.append(Component.literal("\n  "))
                    .append(Component.literal(entry.usage()).withStyle(style -> style
                            .withColor(ChatFormatting.AQUA)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/" + entry.path() + " "))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                    Component.literal("Clic para escribirlo")))))
                    .append(Component.literal(" — " + entry.description()).withStyle(ChatFormatting.GRAY));
        }
        source.sendSuccess(() -> message, false);
        return visible.size();
    }

    /** Si existe el comando con ese camino de literales y quien pregunta puede usar cada nodo. */
    private static boolean canUse(CommandDispatcher<CommandSourceStack> dispatcher, CommandSourceStack source, String path) {
        CommandNode<CommandSourceStack> node = dispatcher.getRoot();
        for (String part : path.split(" ")) {
            node = node.getChild(part);
            if (node == null || !node.canUse(source)) {
                return false;
            }
        }
        return true;
    }

    private static Set<String> roots() {
        Set<String> roots = new LinkedHashSet<>();
        for (Entry entry : ENTRIES) {
            roots.add(entry.root());
        }
        return roots;
    }
}
