package xyz.w4ve.shapeboard;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * ShapeBoard: tracks blocks broken/placed inside ARBITRARILY shaped zones
 * (drawn with marker block lines in the sky) and shows a per-player
 * leaderboard sidebar when entering the zone.
 * 100% server-side: players install nothing.
 */
public class ShapeBoard implements ModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("shapeboard");
	public static ShapeBoard INSTANCE;

	public MinecraftServer server;
	public final ShapeStore store = new ShapeStore();
	public final SidebarManager sidebar = new SidebarManager();
	private final Map<UUID, String> insideShape = new HashMap<>();
	private int tickCounter;

	/** Do not repeat the enter/leave lines for the same shape within this window. */
	public static final long NOTICE_COOLDOWN_MS = 15 * 60 * 1000L;
	/** uuid + shape -> when we last talked to that player about it. */
	private final Map<String, Long> lastNotice = new HashMap<>();
	/** Players whose entry was announced, so the matching exit line is allowed. */
	private final Set<String> announced = new HashSet<>();

	@Override
	public void onInitialize() {
		INSTANCE = this;

		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			server = s;
			store.load(s);
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(store::save);
		ServerTickEvents.END_SERVER_TICK.register(this::tick);

		PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) ->
				count(world, pos, player, true));

		// Every join starts from a clean slate, whatever happened on the way out.
		// If the cleanup on DISCONNECT is ever skipped, the player comes back
		// (e.g. from another server behind the proxy) with stale state: ShapeBoard
		// thinks the sidebar is already up and only sends score updates for an
		// objective the new client never received, so they see the global one.
		ServerPlayConnectionEvents.JOIN.register((handler, sender, srv) -> {
			forgetPlayer(handler.player.getUUID());
		});

		// Run before every other mod's DISCONNECT listener: Fabric stops the chain
		// at the first listener that throws (Server Waypoint 4.1.0 does, silently),
		// and everything registered after it never hears about the disconnect.
		ResourceLocation early = ResourceLocation.fromNamespaceAndPath("shapeboard", "early");
		ServerPlayConnectionEvents.DISCONNECT.addPhaseOrdering(early, Event.DEFAULT_PHASE);
		ServerPlayConnectionEvents.DISCONNECT.register(early, (handler, srv) -> {
			// Hop to the server thread: these maps are only safe there. Skip it if
			// the player is already back on a new connection, whose state is live.
			UUID id = handler.player.getUUID();
			srv.execute(() -> {
				ServerPlayer now = srv.getPlayerList().getPlayer(id);
				if (now != null && now.connection != handler) return;
				forgetPlayer(id);
			});
		});

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				ShapeBoardCommand.register(dispatcher));

		LOGGER.info("ShapeBoard ready");
	}

	/** Common counting entry point (break from the event, place from the mixin). */
	public void count(Level world, BlockPos pos, Player player, boolean isBreak) {
		if (server == null || world.isClientSide()) return;
		Shape shape = store.shapeAt(world.dimension().location().toString(), pos.getX(), pos.getZ());
		if (shape == null || !shape.countsY(pos.getY())) return;
		Objective obj = getOrCreateObjective(shape, isBreak);
		server.getScoreboard().getOrCreatePlayerScore(ScoreHolder.forNameOnly(player.getScoreboardName()), obj).add(1);
		// Push instantly to viewers. Both kinds are pushed because a viewer may
		// be watching the other metric; the refresh only sends actual diffs.
		sidebar.onScoreChange(server, store, shape.id);
	}

	public Objective getOrCreateObjective(Shape shape, boolean isBreak) {
		Scoreboard sb = server.getScoreboard();
		String name = isBreak ? shape.breakObjective() : shape.placeObjective();
		Objective obj = sb.getObjective(name);
		if (obj == null) {
			Component display = Component.literal(shape.displayName + (isBreak ? " Digs" : " Placed"))
					.withStyle(ChatFormatting.GOLD);
			obj = sb.addObjective(name, ObjectiveCriteria.DUMMY, display,
					ObjectiveCriteria.RenderType.INTEGER, true, null);
		}
		return obj;
	}

	private void tick(MinecraftServer server) {
		if (++tickCounter % 20 != 0) return;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player.hasDisconnected()) continue;
			Shape shape = store.shapeAt(player.level().dimension().location().toString(),
					Mth.floor(player.getX()), Mth.floor(player.getZ()));
			String prev = insideShape.get(player.getUUID());
			String cur = shape == null ? null : shape.id;
			if (!Objects.equals(prev, cur)) {
				if (prev != null) onExit(player, store.byId(prev));
				if (shape != null) onEnter(player, shape);
				if (cur == null) insideShape.remove(player.getUUID());
				else insideShape.put(player.getUUID(), cur);
			}
		}
		sidebar.tick(server, store);
	}

	private void onEnter(ServerPlayer player, Shape shape) {
		if (isFakePlayer(player)) return;
		boolean hidden = store.isHidden(player.getUUID());
		if (!hidden) sidebar.show(player, shape);

		// The sidebar always follows the player; the notices do not. Crossing
		// the border of a big zone happens a lot, so they are muted per player
		// and rate limited per shape.
		String key = noticeKey(player, shape);
		long now = System.currentTimeMillis();
		Long last = lastNotice.get(key);
		if (store.isQuiet(player.getUUID()) || (last != null && now - last < NOTICE_COOLDOWN_MS)) return;
		boolean firstTime = last == null;
		lastNotice.put(key, now);
		announced.add(key);

		// Above the hotbar, where it fades on its own instead of piling up in the chat.
		player.displayClientMessage(Component.literal("You entered ").withStyle(ChatFormatting.WHITE)
				.append(Component.literal(shape.displayName).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
				.append(Component.literal(". Blocks here count toward the leaderboard.")
						.withStyle(ChatFormatting.WHITE)), true);
		// The tips are only worth showing once, not on every single crossing. They stay in the
		// chat because their commands are clickable.
		if (!firstTime) return;
		if (hidden) {
			player.sendSystemMessage(prefix()
					.append(Component.literal("Sidebar is off. Run ").withStyle(ChatFormatting.GRAY))
					.append(command("/shapeboard show"))
					.append(Component.literal(" to see the leaderboard.").withStyle(ChatFormatting.GRAY)));
		} else {
			player.sendSystemMessage(prefix()
					.append(Component.literal("Run ").withStyle(ChatFormatting.GRAY))
					.append(command("/shapeboard hide"))
					.append(Component.literal(" to hide the sidebar, ").withStyle(ChatFormatting.GRAY))
					.append(command("/shapeboard quiet"))
					.append(Component.literal(" to mute these messages.").withStyle(ChatFormatting.GRAY)));
		}
	}

	private void onExit(ServerPlayer player, Shape shape) {
		if (isFakePlayer(player)) return;
		sidebar.hide(player);
		if (shape == null) return;
		String key = noticeKey(player, shape);
		// Only say goodbye if the matching hello was actually said.
		if (!announced.remove(key)) return;
		lastNotice.put(key, System.currentTimeMillis());
		player.displayClientMessage(Component.literal("You left " + shape.displayName + ".")
				.withStyle(ChatFormatting.GRAY), true);
	}

	private void forgetPlayer(UUID id) {
		insideShape.remove(id);
		announced.removeIf(k -> k.startsWith(id + "/"));
		sidebar.forget(id);
	}

	private static String noticeKey(ServerPlayer player, Shape shape) {
		return player.getUUID() + "/" + shape.id;
	}

	/** Shape the player is standing in right now (or null). */
	public Shape currentShape(ServerPlayer player) {
		return store.shapeAt(player.level().dimension().location().toString(),
				Mth.floor(player.getX()), Mth.floor(player.getZ()));
	}

	/** Sidebar/messages do not apply to fake players (carpet bots). */
	public static boolean isFakePlayer(ServerPlayer player) {
		return player.getClass() != ServerPlayer.class;
	}

	public static MutableComponent prefix() {
		return Component.literal("[").withStyle(ChatFormatting.DARK_GRAY)
				.append(Component.literal("ShapeBoard").withStyle(ChatFormatting.GOLD))
				.append(Component.literal("] ").withStyle(ChatFormatting.DARK_GRAY));
	}

	public static Component command(String cmd) {
		return Component.literal(cmd).withStyle(style -> style
				.withColor(ChatFormatting.YELLOW)
				.withBold(true)
				.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cmd))
				.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to run"))));
	}
}
