package com.raeunafk;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.inject.Inject;

import com.google.inject.Provides;

import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.TileObject;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.DecorativeObjectDespawned;
import net.runelite.api.events.DecorativeObjectSpawned;
import net.runelite.api.events.GameObjectDespawned;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.GroundObjectDespawned;
import net.runelite.api.events.GroundObjectSpawned;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WallObjectDespawned;
import net.runelite.api.events.WallObjectSpawned;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.Notifier;
import net.runelite.client.audio.AudioPlayer;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.Text;

@PluginDescriptor(
	name = "Raeun AFK Helper",
	description = "Darkens the screen with a countdown during the AFK sections of the Prison of Raeun agility course, plus highlights and a lap tracker",
	tags = {"agility", "afk", "raeun", "graveyard", "overlay", "timer"}
)
public class RaeunAfkPlugin extends Plugin
{
	/** Container id of the player's inventory. */
	private static final int INVENTORY_CONTAINER_ID = 93;

	/** A jump to the next stone takes five ticks, so after this many the character has stopped. */
	private static final int MAX_STONE_TICKS = 8;

	/** Reads a lap time like "1:55.20" out of the "Lap duration" game message. */
	private static final Pattern LAP_TIME = Pattern.compile("(\\d+):(\\d+)(?:\\.(\\d+))?");

	@Inject
	private Client client;

	@Inject
	private RaeunAfkConfig config;

	@Inject
	private ConfigManager configManager;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private Notifier notifier;

	@Inject
	private ItemManager itemManager;

	@Inject
	private ScheduledExecutorService executor;

	@Inject
	private AudioPlayer audioPlayer;

	@Inject
	private RaeunAfkOverlay overlay;

	@Inject
	private RaeunAfkHighlightOverlay highlightOverlay;

	@Inject
	private RaeunAfkStatsPanel statsPanel;

	// ---- AFK countdown state ---------------------------------------------------------------

	private Section activeSection;
	private int startTick = -1;
	private int durationTicks = -1;

	// length including the jumps that led into the section, for the progress bar
	private int totalTicks = -1;

	// The stepping stones and the ship gaps don't make the player busy, so they are followed by
	// the player's jump and landing animations instead.
	private AutoJump autoJump;
	private boolean onStones;
	private boolean wasJumping;
	private int jumpStartTick = -1;

	// tick of the last click in the game world, used to hide the overlay for a moment. -1 = none
	private int lastClickTick = -1;

	// the BUSY state flips a couple of times around logging in, ignore those
	private boolean wasLoggedOut;
	private int skipBusy;

	// ---- scene objects ---------------------------------------------------------------------

	private final Set<TileObject> obstacles = new HashSet<>();
	private final Set<TileObject> chests = new HashSet<>();
	private final Set<TileObject> stones = new HashSet<>();
	private final Map<Integer, Boolean> safeStones = new HashMap<>(); // by object id

	// ---- lap tracker state -----------------------------------------------------------------

	private int laps;
	private double lastLapSeconds = -1;
	private double bestLapSeconds = -1;
	private long agilityXpGained;
	private long xpStartMs = -1;
	private boolean wasInside;

	// rates are only recalculated every few seconds so the panel doesn't flicker
	private static final long RATE_REFRESH_MS = 10_000;
	private long ratesUpdatedMs;
	private long xpPerHour = -1;
	private long treasurePerHour = -1;
	private int lastAgilityXp = -1;
	private int treasureGained;
	private int lastTreasureCount = -1;
	private long sessionStartMs = -1;

	@Provides
	RaeunAfkConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(RaeunAfkConfig.class);
	}

	@Override
	protected void startUp()
	{
		overlayManager.add(overlay);
		overlayManager.add(highlightOverlay);
		overlayManager.add(statsPanel);
	}

	@Override
	protected void shutDown()
	{
		overlayManager.remove(overlay);
		overlayManager.remove(highlightOverlay);
		overlayManager.remove(statsPanel);
		clearObjects();
		reset();
	}

	// ---- getters used by the overlays ------------------------------------------------------

	Set<TileObject> getObstacles()
	{
		return obstacles;
	}

	Set<TileObject> getChests()
	{
		return chests;
	}

	Set<TileObject> getStones()
	{
		return stones;
	}

	boolean isSafeStone(int objectId)
	{
		return safeStones.getOrDefault(objectId, false);
	}

	Section getActiveSection()
	{
		return activeSection;
	}

	/** Length of the visible part of the current section, in ticks. */
	int getVisibleTotalTicks()
	{
		return Math.max(1, totalTicks - leadTicks());
	}

	boolean chestOpened()
	{
		return client.getVarbitValue(CourseData.CHEST_OPENED_VARBIT) != 0;
	}

	boolean insidePrison()
	{
		Player player = client.getLocalPlayer();
		if (player == null)
		{
			return false;
		}
		WorldPoint location = player.getWorldLocation();
		return location != null && CourseData.REGION_IDS.contains(location.getRegionID());
	}

	// ---- config ----------------------------------------------------------------------------

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!RaeunAfkConfig.GROUP.equals(event.getGroup()) || !"resetStats".equals(event.getKey()))
		{
			return;
		}
		if (config.resetStats())
		{
			resetStats();
			configManager.setConfiguration(RaeunAfkConfig.GROUP, "resetStats", false);
		}
	}

	// ---- game state ------------------------------------------------------------------------

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();
		switch (state)
		{
			case HOPPING:
			case LOGIN_SCREEN:
			case LOGGING_IN:
				wasLoggedOut = true;
				break;
			case LOGGED_IN:
				if (wasLoggedOut)
				{
					skipBusy = 2;
					wasLoggedOut = false;
				}
				break;
			case LOADING:
				clearObjects();
				if (wasLoggedOut)
				{
					skipBusy = 2;
				}
				break;
			default:
				break;
		}

		// Crossing into a new part of the map goes LOADING -> LOGGED_IN. That happens in the middle
		// of a section, so it must not end the countdown.
		if (state != GameState.LOADING && state != GameState.LOGGED_IN)
		{
			reset();
		}
	}

	// ---- AFK countdown ---------------------------------------------------------------------

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		if (event.getVarbitId() != VarbitID.BUSY)
		{
			return;
		}

		if (skipBusy > 0)
		{
			skipBusy--;
			return;
		}

		// The character is free again: the AFK section is over.
		if (event.getValue() == 0)
		{
			finishSection();
			return;
		}

		Player player = client.getLocalPlayer();
		if (player == null)
		{
			return;
		}

		WorldPoint location = player.getWorldLocation();
		Section section = location == null ? null : Section.byStartPoint(location);

		if (section == null)
		{
			if (autoJump != null)
			{
				reset(); // went somewhere else than the section we were counting down to
			}
			if (config.debugLog() && location != null)
			{
				chat("busy started at x=" + location.getX() + " y=" + location.getY() + " (not an AFK start tile)");
			}
			return;
		}

		// when the ship gaps led here, keep their length so the progress bar doesn't jump back
		boolean chained = autoJump != null && activeSection == section;
		startCountdown(section, section.getTicks(), chained ? totalTicks : section.getTicks());
		autoJump = null;
		onStones = onStones && section == Section.STEPPING_STONES;
		lastClickTick = -1; // a fresh section always shows the overlay straight away
	}

	/**
	 * Follows the parts of the course where the player isn't busy: the stepping stones, the
	 * start platform and the ship gaps. Each landing puts the countdown right again, so it stays correct
	 * when some of the jumps are sped up by clicking. (Approach from Hampo's plugin.)
	 */
	@Subscribe
	public void onAnimationChanged(AnimationChanged event)
	{
		Player player = client.getLocalPlayer();
		if (player == null || player != event.getActor() || !insidePrison())
		{
			return;
		}

		int animation = player.getAnimation();
		switch (animation)
		{
			case AnimationID.HUMAN_YAMA_SHORTJUMP02:
				if (onStones)
				{
					jumpStartTick = client.getTickCount();
				}
				break;
			case AnimationID.POR_JUMP_TO_SIDEWALL:
				break;
			case AnimationID.POR_HUMAN_LAND_150:
				if (wasJumping)
				{
					landedOnStone(player.getWorldLocation());
				}
				break;
			case AnimationID.POR_HUMAN_LAND_120:
				if (wasJumping)
				{
					landedOnShip(player.getWorldLocation());
				}
				break;
			case -1:
				if (wasJumping && onStones)
				{
					completeSection(); // jumped off the last stone
				}
				jumpStartTick = -1;
				break;
			default:
				if (autoJump != null)
				{
					reset();
				}
				break;
		}

		wasJumping = animation == AnimationID.HUMAN_YAMA_SHORTJUMP02;
	}

	// These leave lastClickTick alone: the click that started the jump may be the first of many
	// when the jumps are done by hand, so the overlay waits for the usual idle time.

	private void landedOnStone(WorldPoint location)
	{
		int ticks = Section.stoneTicksRemaining(location);
		if (ticks < 0)
		{
			if (onStones)
			{
				reset();
			}
			return;
		}

		startCountdown(Section.STEPPING_STONES, ticks, Section.STEPPING_STONES.getTicks());
		autoJump = null;
		onStones = true;
		jumpStartTick = -1;
	}

	private void landedOnShip(WorldPoint location)
	{
		AutoJump jump = AutoJump.byLandingPoint(location);
		if (jump == null)
		{
			if (autoJump != null)
			{
				reset();
			}
			if (config.debugLog() && location != null)
			{
				chat("landed at x=" + location.getX() + " y=" + location.getY() + " (not an AFK jump)");
			}
			return;
		}

		startCountdown(jump.getSection(), jump.getTicksRemaining(), jump.getTotalTicks());
		autoJump = jump;
		onStones = false;
		jumpStartTick = -1;
	}

	/** Stops the countdown when the character isn't carrying on by itself after all. */
	private void checkStillJumping()
	{
		int now = client.getTickCount();
		Player player = client.getLocalPlayer();
		WorldPoint location = player == null ? null : player.getWorldLocation();

		if (onStones)
		{
			boolean missedLanding = jumpStartTick >= 0 && now - jumpStartTick > 2;
			if (missedLanding || now - startTick > MAX_STONE_TICKS || !Section.isOnStoneRow(location))
			{
				reset();
			}
		}

		if (autoJump != null)
		{
			if (now - startTick > autoJump.getMaxStepTicks() || !autoJump.isOnPath(location))
			{
				reset();
			}
		}
	}

	private void startCountdown(Section section, int ticks, int total)
	{
		activeSection = section;
		startTick = client.getTickCount();
		durationTicks = ticks;
		totalTicks = total;
		startSessionIfNeeded();

		if (config.debugLog())
		{
			chat(section.getDisplayName() + " started: " + ticks + " ticks");
		}
	}

	private void finishSection()
	{
		if (activeSection != null)
		{
			int elapsed = client.getTickCount() - startTick;
			if (config.debugLog())
			{
				chat(activeSection.getDisplayName() + " ended after " + elapsed + " ticks, expected " + durationTicks);
			}
			// only a section that ran to the end counts, not one cut short by a click
			if (elapsed >= durationTicks - 2)
			{
				completeSection();
				return;
			}
		}
		reset();
	}

	private void completeSection()
	{
		notifier.notify(config.sectionEndNotification(), activeSection.getDisplayName() + " complete");
		if (config.playSound() && config.soundVolume() > 0)
		{
			playChime();
		}
		reset();
	}

	/** Ticks left until we should stop darkening, or -1 if the overlay should be hidden. */
	int ticksRemaining()
	{
		if (!config.enabled() || activeSection == null || startTick < 0)
		{
			return -1;
		}
		if (!config.enabledSections().contains(activeSection))
		{
			return -1;
		}

		int now = client.getTickCount();
		// RuneLite raises the tick count right after the tick's events, so one tick after a section
		// starts the count is already one ahead of the ticks that have really passed
		int left = startTick + durationTicks + 1 - now - leadTicks();
		if (left <= 0)
		{
			return -1;
		}

		// A recent click hides the overlay; the countdown itself keeps running.
		if (lastClickTick >= 0 && now - lastClickTick < idleTicks())
		{
			return -1;
		}
		return left;
	}

	private int leadTicks()
	{
		return activeSection == null ? config.leadTicks() : activeSection.getLeadTicks(config.leadTicks());
	}

	private int idleTicks()
	{
		return (int) Math.ceil(config.reshowAfterSeconds() / 0.6);
	}

	private void reset()
	{
		activeSection = null;
		startTick = -1;
		durationTicks = -1;
		totalTicks = -1;
		lastClickTick = -1;
		autoJump = null;
		onStones = false;
		jumpStartTick = -1;
	}

	// ---- clicks and menu -------------------------------------------------------------------

	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		MenuAction action = event.getMenuAction();

		// Only clicks in the game world hide the overlay. Switching tabs or using
		// inventory items doesn't.
		if (isWorldClick(action))
		{
			lastClickTick = client.getTickCount();
		}

		if (config.debugLog() && isObjectAction(action))
		{
			chat("id=" + event.getId() + " target=" + event.getMenuTarget() + " option=" + event.getMenuOption());
		}
	}

	@Subscribe
	public void onMenuEntryAdded(MenuEntryAdded event)
	{
		if (event.getType() != MenuAction.GAME_OBJECT_FIRST_OPTION.getId())
		{
			return;
		}

		MenuEntry entry = event.getMenuEntry();
		int id = entry.getIdentifier();

		if (id == CourseData.FINAL_JUMP_ID)
		{
			// final jump goes to the bottom of the menu until the chest has been opened
			if (config.requireChest() && !chestOpened())
			{
				entry.setDeprioritized(true);
			}
		}
		else if (CourseData.isSteppingStone(id))
		{
			boolean unsafe = !safeStones.getOrDefault(id, true);
			if (config.blockManualStones() || (config.preventUnsafeStones() && unsafe))
			{
				entry.setDeprioritized(true);
			}
		}
	}

	private static boolean isObjectAction(MenuAction action)
	{
		return action == MenuAction.GAME_OBJECT_FIRST_OPTION
			|| action == MenuAction.GAME_OBJECT_SECOND_OPTION
			|| action == MenuAction.GAME_OBJECT_THIRD_OPTION
			|| action == MenuAction.GAME_OBJECT_FOURTH_OPTION
			|| action == MenuAction.GAME_OBJECT_FIFTH_OPTION;
	}

	private static boolean isWorldClick(MenuAction action)
	{
		switch (action)
		{
			case WALK:
			case GAME_OBJECT_FIRST_OPTION:
			case GAME_OBJECT_SECOND_OPTION:
			case GAME_OBJECT_THIRD_OPTION:
			case GAME_OBJECT_FOURTH_OPTION:
			case GAME_OBJECT_FIFTH_OPTION:
			case NPC_FIRST_OPTION:
			case NPC_SECOND_OPTION:
			case NPC_THIRD_OPTION:
			case NPC_FOURTH_OPTION:
			case NPC_FIFTH_OPTION:
			case GROUND_ITEM_FIRST_OPTION:
			case GROUND_ITEM_SECOND_OPTION:
			case GROUND_ITEM_THIRD_OPTION:
			case GROUND_ITEM_FOURTH_OPTION:
			case GROUND_ITEM_FIFTH_OPTION:
				return true;
			default:
				return false;
		}
	}

	// ---- stepping stone safety -------------------------------------------------------------

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (client.getGameState() == GameState.LOGGED_IN && client.getLocalPlayer() != null)
		{
			boolean inside = insidePrison();
			if (wasInside && !inside)
			{
				resetXpSession(); // left the course: the XP session ends
			}
			wasInside = inside;
		}

		checkStillJumping();

		for (TileObject stone : stones)
		{
			ObjectComposition composition = client.getObjectDefinition(stone.getId());
			if (composition == null)
			{
				continue;
			}

			boolean safe;
			if (composition.getImpostorIds() == null)
			{
				safe = composition.getId() == CourseData.SAFE_STONE_ID;
			}
			else
			{
				ObjectComposition impostor = composition.getImpostor();
				safe = impostor != null && impostor.getId() == CourseData.SAFE_STONE_ID;
			}
			safeStones.put(stone.getId(), safe);
		}
	}

	// ---- object tracking -------------------------------------------------------------------

	@Subscribe
	public void onGameObjectSpawned(GameObjectSpawned e)
	{
		track(e.getGameObject());
	}

	@Subscribe
	public void onGameObjectDespawned(GameObjectDespawned e)
	{
		untrack(e.getGameObject());
	}

	@Subscribe
	public void onWallObjectSpawned(WallObjectSpawned e)
	{
		track(e.getWallObject());
	}

	@Subscribe
	public void onWallObjectDespawned(WallObjectDespawned e)
	{
		untrack(e.getWallObject());
	}

	@Subscribe
	public void onGroundObjectSpawned(GroundObjectSpawned e)
	{
		track(e.getGroundObject());
	}

	@Subscribe
	public void onGroundObjectDespawned(GroundObjectDespawned e)
	{
		untrack(e.getGroundObject());
	}

	@Subscribe
	public void onDecorativeObjectSpawned(DecorativeObjectSpawned e)
	{
		track(e.getDecorativeObject());
	}

	@Subscribe
	public void onDecorativeObjectDespawned(DecorativeObjectDespawned e)
	{
		untrack(e.getDecorativeObject());
	}

	private void track(TileObject object)
	{
		if (object == null)
		{
			return;
		}

		int id = object.getId();
		if (CourseData.HIGHLIGHT_IDS.contains(id))
		{
			obstacles.add(object);
		}
		else if (id == CourseData.CHEST_ID)
		{
			chests.add(object);
		}
		else if (CourseData.isSteppingStone(id))
		{
			stones.add(object);
		}
	}

	private void untrack(TileObject object)
	{
		if (object == null)
		{
			return;
		}

		obstacles.remove(object);
		chests.remove(object);
		if (stones.remove(object))
		{
			safeStones.remove(object.getId());
		}
	}

	private void clearObjects()
	{
		obstacles.clear();
		chests.clear();
		stones.clear();
		safeStones.clear();
	}

	// ---- lap tracker -----------------------------------------------------------------------

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		if (event.getType() != ChatMessageType.GAMEMESSAGE || !insidePrison())
		{
			return;
		}

		String message = Text.removeTags(event.getMessage());
		if (message.contains("lap count is"))
		{
			laps++;
			startSessionIfNeeded();
		}
		else if (message.startsWith("Lap duration"))
		{
			parseLapDuration(message);
		}
	}

	private void parseLapDuration(String message)
	{
		Matcher matcher = LAP_TIME.matcher(message);
		if (!matcher.find())
		{
			if (config.debugLog())
			{
				chat("couldn't read a lap time from: " + message);
			}
			return;
		}

		double seconds = Integer.parseInt(matcher.group(1)) * 60 + Integer.parseInt(matcher.group(2));
		if (matcher.group(3) != null)
		{
			seconds += Double.parseDouble("0." + matcher.group(3));
		}

		lastLapSeconds = seconds;
		if (bestLapSeconds < 0 || seconds < bestLapSeconds)
		{
			bestLapSeconds = seconds;
		}
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		if (event.getSkill() != Skill.AGILITY)
		{
			return;
		}

		int xp = event.getXp();
		if (lastAgilityXp >= 0 && insidePrison())
		{
			int delta = xp - lastAgilityXp;
			if (delta > 0)
			{
				agilityXpGained += delta;
				if (xpStartMs < 0)
				{
					xpStartMs = System.currentTimeMillis();
				}
			}
		}
		lastAgilityXp = xp;
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (event.getContainerId() != INVENTORY_CONTAINER_ID)
		{
			return;
		}

		int count = 0;
		for (Item item : event.getItemContainer().getItems())
		{
			if (item.getId() > 0 && "Sunken treasure".equals(itemManager.getItemComposition(item.getId()).getName()))
			{
				count += item.getQuantity();
			}
		}

		// only count treasure picked up on the course, not bank withdrawals
		if (lastTreasureCount >= 0 && count > lastTreasureCount && insidePrison())
		{
			treasureGained += count - lastTreasureCount;
			startSessionIfNeeded();
		}
		lastTreasureCount = count;
	}

	private void startSessionIfNeeded()
	{
		if (sessionStartMs < 0)
		{
			sessionStartMs = System.currentTimeMillis();
		}
	}

	private void resetStats()
	{
		laps = 0;
		lastLapSeconds = -1;
		bestLapSeconds = -1;
		treasureGained = 0;
		sessionStartMs = -1;
		resetXpSession();
	}

	private void resetXpSession()
	{
		agilityXpGained = 0;
		xpStartMs = -1;
		xpPerHour = -1;
		ratesUpdatedMs = 0;
	}

	boolean hasStats()
	{
		return laps > 0 || agilityXpGained > 0 || treasureGained > 0;
	}

	int getLaps()
	{
		return laps;
	}

	double getLastLapSeconds()
	{
		return lastLapSeconds;
	}

	double getBestLapSeconds()
	{
		return bestLapSeconds;
	}

	int getTreasureGained()
	{
		return treasureGained;
	}

	long getAgilityXpGained()
	{
		return agilityXpGained;
	}

	long getAgilityXpPerHour()
	{
		refreshRatesIfStale();
		return xpPerHour;
	}

	long getTreasurePerHour()
	{
		refreshRatesIfStale();
		return treasurePerHour;
	}

	private void refreshRatesIfStale()
	{
		long now = System.currentTimeMillis();
		if (now - ratesUpdatedMs < RATE_REFRESH_MS)
		{
			return;
		}
		ratesUpdatedMs = now;
		xpPerHour = rate(agilityXpGained, xpStartMs, now);
		treasurePerHour = rate(treasureGained, sessionStartMs, now);
	}

	/** Amount per hour, or -1 until a minute has passed (rates are meaningless before). */
	private static long rate(long amount, long startMs, long now)
	{
		if (startMs < 0 || now - startMs < 60_000)
		{
			return -1;
		}
		return Math.round(amount / ((now - startMs) / 3_600_000.0));
	}

	// ---- chime -----------------------------------------------------------------------------

	private void playChime()
	{
		// RuneLite's AudioPlayer takes the gain in decibels
		final float gain = (float) (20.0 * Math.log10(config.soundVolume() / 100.0));
		executor.submit(() ->
		{
			try
			{
				audioPlayer.play(RaeunAfkPlugin.class, "chime.wav", gain);
			}
			catch (Exception ignored)
			{
				// no audio device or unsupported format: the chime is optional
			}
		});
	}

	// ----------------------------------------------------------------------------------------

	private void chat(String message)
	{
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "[RaeunAFK] " + message, null);
	}
}