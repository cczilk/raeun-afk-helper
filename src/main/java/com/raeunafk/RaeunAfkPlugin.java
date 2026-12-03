package com.raeunafk;

import com.google.inject.Provides;
import java.io.BufferedInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.concurrent.ScheduledExecutorService;
import java.util.regex.Pattern;
import javax.inject.Inject;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;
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
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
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
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.Notifier;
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
	private RaeunAfkOverlay overlay;

	@Inject
	private RaeunAfkHighlightOverlay highlightOverlay;

	@Inject
	private RaeunAfkStatsPanel statsPanel;

	// ---- AFK countdown state ---------------------------------------------------------------

	private Section activeSection;
	private int startTick = -1;
	private int durationTicks = -1;

	// tick of the last click in the game world, used to hide the overlay for a moment. -1 = none
	private int lastClickTick = -1;

	// the BUSY state flips a couple of times around logging in, ignore those
	private boolean wasLoggedOut;
	private int skipBusy;

	// ---- scene objects ---------------------------------------------------------------------

	private final Set<TileObject> obstacles = new HashSet<>();
	private final Set<TileObject> chests = new HashSet<>();
	private final Set<TileObject> stoneObjects = new HashSet<>();
	private final Set<TileObject> stoneClickboxes = new HashSet<>();
	private final Map<WorldPoint, Boolean> safeStones = new HashMap<>();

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

	Set<TileObject> getStoneClickboxes()
	{
		return stoneClickboxes;
	}

	boolean isSafeStone(WorldPoint location)
	{
		return safeStones.getOrDefault(location, false);
	}

	Section getActiveSection()
	{
		return activeSection;
	}

	/** Length of the visible part of the current section, in ticks. */
	int getVisibleTotalTicks()
	{
		return Math.max(1, durationTicks - config.leadTicks());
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
		reset();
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
			if (config.debugLog() && location != null)
			{
				chat("busy started at x=" + location.getX() + " y=" + location.getY() + " (not an AFK start tile)");
			}
			return;
		}

		activeSection = section;
		startTick = client.getTickCount();
		durationTicks = section.getTicks();
		lastClickTick = -1; // a fresh section always shows the overlay straight away
		startSessionIfNeeded();

		if (config.debugLog())
		{
			chat(section.getDisplayName() + " started: " + section.getTicks() + " ticks");
		}
	}

	private void finishSection()
	{
		if (activeSection != null)
		{
			int elapsed = client.getTickCount() - startTick;
			// only a section that ran to the end counts, not one cut short by a click
			if (elapsed >= durationTicks - 2)
			{
				notifier.notify(config.sectionEndNotification(), activeSection.getDisplayName() + " complete");
				if (config.playSound() && config.soundVolume() > 0)
				{
					playChime();
				}
			}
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
		int left = startTick + durationTicks - now - config.leadTicks();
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

	private int idleTicks()
	{
		return (int) Math.ceil(config.reshowAfterSeconds() / 0.6);
	}

	private void reset()
	{
		activeSection = null;
		startTick = -1;
		durationTicks = -1;
		lastClickTick = -1;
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
		else if (id == CourseData.STEPPING_STONE_CLICK_ID)
		{
			if (config.blockManualStones())
			{
				entry.setDeprioritized(true);
				return;
			}
			if (!config.preventUnsafeStones())
			{
				return;
			}

			WorldView worldView = client.getWorldView(entry.getWorldViewId());
			if (worldView == null)
			{
				return;
			}
			WorldPoint point = WorldPoint.fromScene(worldView, event.getActionParam0(), event.getActionParam1(), worldView.getPlane());
			if (!safeStones.getOrDefault(point, true))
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

		if (stoneObjects.isEmpty())
		{
			return;
		}

		for (TileObject stone : stoneObjects)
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
			safeStones.put(stone.getWorldLocation(), safe);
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
		else if (id == CourseData.STEPPING_STONE_CLICK_ID)
		{
			stoneClickboxes.add(object);
		}
		else if (id >= CourseData.FIRST_STONE_ID && id <= CourseData.LAST_STONE_ID)
		{
			stoneObjects.add(object);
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
		stoneClickboxes.remove(object);
		if (stoneObjects.remove(object))
		{
			safeStones.remove(object.getWorldLocation());
		}
	}

	private void clearObjects()
	{
		obstacles.clear();
		chests.clear();
		stoneObjects.clear();
		stoneClickboxes.clear();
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
		final int volume = config.soundVolume();
		executor.submit(() ->
		{
			try (InputStream in = RaeunAfkPlugin.class.getResourceAsStream("chime.wav"))
			{
				if (in == null)
				{
					return;
				}
				try (AudioInputStream audio = AudioSystem.getAudioInputStream(new BufferedInputStream(in)))
				{
					Clip clip = AudioSystem.getClip();
					clip.open(audio);
					if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN))
					{
						FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
						float db = (float) (20.0 * Math.log10(volume / 100.0));
						gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
					}
					clip.addLineListener(event ->
					{
						if (event.getType() == LineEvent.Type.STOP)
						{
							clip.close();
						}
					});
					clip.start();
				}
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
