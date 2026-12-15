package com.raeunafk;

import java.awt.Color;
import java.util.EnumSet;
import java.util.Set;

import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Notification;
import net.runelite.client.config.Range;

@ConfigGroup(RaeunAfkConfig.GROUP)
public interface RaeunAfkConfig extends Config
{
	String GROUP = "raeunafk";

	enum TextPosition
	{
		TOP("Top"),
		CENTER("Center"),
		BOTTOM("Bottom");

		private final String label;

		TextPosition(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	// ---- Overlay & tracker -----------------------------------------------------------------

	@ConfigSection(name = "Overlay & tracker", description = "The dark AFK screen and the lap tracker", position = 0)
	String overlaySection = "overlaySection";

	@ConfigItem(keyName = "enabled", name = "Enable overlay", description = "Darken the game screen during AFK sections", section = overlaySection, position = 0)
	default boolean enabled()
	{
		return true;
	}

	@ConfigItem(keyName = "enabledSections", name = "Overlay sections", description = "Only the ticked sections darken the screen", section = overlaySection, position = 1)
	default Set<Section> enabledSections()
	{
		return EnumSet.allOf(Section.class);
	}

	@Alpha
	@ConfigItem(keyName = "overlayColor", name = "Overlay colour", description = "Colour and opacity of the overlay", section = overlaySection, position = 2)
	default Color overlayColor()
	{
		return new Color(0, 0, 0, 180);
	}

	@ConfigItem(keyName = "showTimer", name = "Show countdown", description = "Show the time remaining on the overlay", section = overlaySection, position = 3)
	default boolean showTimer()
	{
		return true;
	}

	@ConfigItem(keyName = "showSectionName", name = "Show section name", description = "Show which section is running above the countdown", section = overlaySection, position = 4)
	default boolean showSectionName()
	{
		return true;
	}

	@ConfigItem(keyName = "showProgressBar", name = "Show progress bar", description = "Show a bar that empties as the section runs out", section = overlaySection, position = 5)
	default boolean showProgressBar()
	{
		return true;
	}

	@ConfigItem(keyName = "textPosition", name = "Text position", description = "Where the countdown is drawn on the screen", section = overlaySection, position = 6)
	default TextPosition textPosition()
	{
		return TextPosition.CENTER;
	}

	@Range(min = 0, max = 150)
	@ConfigItem(keyName = "textSize", name = "Text size", description = "Size of the countdown text. 0 = scale automatically with the window", section = overlaySection, position = 7)
	default int textSize()
	{
		return 0;
	}

	@ConfigItem(keyName = "textColor", name = "Text colour", description = "Colour of the countdown, section name and progress bar", section = overlaySection, position = 8)
	default Color textColor()
	{
		return Color.WHITE;
	}

	@Range(min = 0, max = 1500)
	@ConfigItem(keyName = "fadeMs", name = "Fade time (ms)", description = "How long the overlay takes to fade in and out. 0 = switch instantly", section = overlaySection, position = 9)
	default int fadeMs()
	{
		return 250;
	}

	@Range(min = 0, max = 10)
	@ConfigItem(keyName = "leadTicks", name = "Lift early (ticks)", description = "Remove the overlay this many ticks before the section ends so you can see the next obstacle. The first shipwreck, Wall 1 and Wall 3 lift one tick later than this", section = overlaySection, position = 10)
	default int leadTicks()
	{
		return 3;
	}

	@Range(min = 0, max = 10)
	@ConfigItem(keyName = "reshowAfterSeconds", name = "Re-show after idle (s)", description = "A click in the game world hides the overlay. It comes back after this many seconds without clicking. 0 = never hide", section = overlaySection, position = 11)
	default int reshowAfterSeconds()
	{
		return 2;
	}

	@ConfigItem(keyName = "showLapTracker", name = "Show lap tracker", description = "Show a small panel with laps, lap times, Agility XP and sunken treasure while you are on the course", section = overlaySection, position = 12)
	default boolean showLapTracker()
	{
		return true;
	}

	@ConfigItem(keyName = "resetStats", name = "Reset tracker", description = "Tick this box to reset the lap tracker. It un-ticks itself", section = overlaySection, position = 13)
	default boolean resetStats()
	{
		return false;
	}

	// ---- Highlights & safety ---------------------------------------------------------------

	@ConfigSection(name = "Highlights & safety", description = "Obstacle, stepping stone and chest highlights, and click protection", position = 1)
	String courseSection = "courseSection";

	@ConfigItem(keyName = "highlightObstacles", name = "Highlight manual obstacles", description = "Tint the obstacles you click by hand (pillars, boats, etc.)", section = courseSection, position = 0)
	default boolean highlightObstacles()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "highlightColor", name = "Obstacle colour", description = "Colour used for the manual-click obstacles", section = courseSection, position = 1)
	default Color highlightColor()
	{
		return new Color(160, 32, 240, 70);
	}

	@ConfigItem(keyName = "highlightSafeStones", name = "Highlight safe stones", description = "Tint the stepping stones that are safe to jump on", section = courseSection, position = 2)
	default boolean highlightSafeStones()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "safeStoneColor", name = "Safe stone colour", description = "Colour used for safe stepping stones", section = courseSection, position = 3)
	default Color safeStoneColor()
	{
		return new Color(0, 255, 0, 70);
	}

	@ConfigItem(keyName = "highlightChest", name = "Highlight chest", description = "Tint the reward chest until it has been opened", section = courseSection, position = 4)
	default boolean highlightChest()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "chestColor", name = "Chest colour", description = "Colour used for the reward chest", section = courseSection, position = 5)
	default Color chestColor()
	{
		return new Color(255, 200, 0, 70);
	}

	@ConfigItem(keyName = "preventUnsafeStones", name = "Prevent unsafe jumps", description = "Push the Jump option on unsafe stepping stones to the bottom of the menu, so a normal left-click doesn't pick it. Right-click still shows it", section = courseSection, position = 6)
	default boolean preventUnsafeStones()
	{
		return true;
	}

	@ConfigItem(keyName = "requireChest", name = "Prevent exit without loot", description = "Push the final jump to the bottom of the menu until the chest has been opened. Turn this off if you have no lockpick or don't want the chest", section = courseSection, position = 7)
	default boolean requireChest()
	{
		return true;
	}

	@ConfigItem(keyName = "blockManualStones", name = "Disable non-AFK stone hopping", description = "Push the Jump option on every manually-clicked stepping stone to the bottom of the menu, so you only use the AFK route. Right-click still shows it", section = courseSection, position = 8)
	default boolean blockManualStones()
	{
		return false;
	}

	// ---- Notifications ---------------------------------------------------------------------

	@ConfigSection(name = "Notifications", description = "Get told when an AFK section is over", position = 2)
	String notificationsSection = "notificationsSection";

	@ConfigItem(keyName = "playSound", name = "Soft chime", description = "Play a short, soft chime when an AFK section finishes", section = notificationsSection, position = 0)
	default boolean playSound()
	{
		return true;
	}

	@Range(min = 0, max = 100)
	@ConfigItem(keyName = "soundVolume", name = "Chime volume", description = "Volume of the chime", section = notificationsSection, position = 1)
	default int soundVolume()
	{
		return 40;
	}

	@ConfigItem(keyName = "sectionEndNotification", name = "RuneLite notification", description = "Also send a normal RuneLite notification when an AFK section finishes", section = notificationsSection, position = 2)
	default Notification sectionEndNotification()
	{
		return Notification.OFF;
	}

	// ---- Debug -----------------------------------------------------------------------------

	@ConfigSection(name = "Debug", description = "Debug", position = 3, closedByDefault = true)
	String debugSection = "debugSection";

	@ConfigItem(keyName = "debugLog", name = "Log obstacle clicks", description = "Print object ids, AFK section starts and unrecognised start tiles to the chat", section = debugSection, position = 0)
	default boolean debugLog()
	{
		return false;
	}
}