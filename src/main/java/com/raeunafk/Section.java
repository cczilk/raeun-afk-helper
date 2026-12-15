package com.raeunafk;

import java.util.HashMap;
import java.util.Map;
import net.runelite.api.coords.WorldPoint;

/**
 * The automatic (AFK-able) sections of the course.
 *
 * Start tiles and tick counts come from the open-source "Prison of Raeun AFK" plugin
 * by Hampo (BSD-2-Clause), https://github.com/Hampo/prison-of-raeun-afk
 */
public enum Section
{
	SHIPWRECK("Shipwreck", 19, new WorldPoint(2727, 10496, 0), 1),
	STEPPING_STONES("Stepping stones", 46, new WorldPoint(2733, 10512, 0)),
	WALL_1("Wall 1", 41, new WorldPoint(2760, 10514, 0), 1),
	WALL_2("Wall 2", 39, new WorldPoint(2747, 10561, 0)),
	SHIPWRECKS("Shipwrecks", 41, new WorldPoint(2705, 10553, 0)),
	WALL_3("Wall 3", 53, new WorldPoint(2680, 10547, 0), 1),
	END("End", 59, new WorldPoint(2691, 10506, 0));

	/** The AFK row of stepping stones: nine stones, two tiles apart, five ticks per jump (Hampo). */
	private static final int STONE_COUNT = 9;
	private static final int STONE_SPACING = 2;
	private static final int TICKS_PER_STONE = 5;

	/** Where the last jump of the AFK row lands. */
	private static final int STONES_END_X = 2752;

	private static final Map<WorldPoint, Section> BY_START_POINT = new HashMap<>();

	static
	{
		for (Section section : values())
		{
			BY_START_POINT.put(section.startPoint, section);
		}
	}

	private final String displayName;
	private final int ticks;
	private final WorldPoint startPoint;
	private final int extraDarkTicks;

	Section(String displayName, int ticks, WorldPoint startPoint)
	{
		this(displayName, ticks, startPoint, 0);
	}

	Section(String displayName, int ticks, WorldPoint startPoint, int extraDarkTicks)
	{
		this.displayName = displayName;
		this.ticks = ticks;
		this.startPoint = startPoint;
		this.extraDarkTicks = extraDarkTicks;
	}

	public String getDisplayName()
	{
		return displayName;
	}

	/** How many ticks the character is locked in for once this section starts. */
	public int getTicks()
	{
		return ticks;
	}

	/**
	 * How many ticks before the end the overlay lifts, given the "Lift early" setting. The
	 * first shipwreck, Wall 1 and Wall 3 end with a wait before the last jump, so they stay dark
	 * one tick longer than the rest.
	 */
	public int getLeadTicks(int configuredTicks)
	{
		return Math.max(0, configuredTicks - extraDarkTicks);
	}

	/** The section that starts when the player is standing on this tile, or null. */
	public static Section byStartPoint(WorldPoint point)
	{
		return BY_START_POINT.get(point);
	}

	/**
	 * Ticks left in the stepping stones section after landing on the stone at this tile,
	 * or -1 if it isn't one of the stones of the AFK row.
	 */
	public static int stoneTicksRemaining(WorldPoint point)
	{
		WorldPoint first = STEPPING_STONES.startPoint;
		if (point == null || point.getPlane() != first.getPlane() || point.getY() != first.getY())
		{
			return -1;
		}

		int offset = point.getX() - first.getX();
		if (offset < 0 || offset % STONE_SPACING != 0 || offset / STONE_SPACING >= STONE_COUNT)
		{
			return -1;
		}
		return STEPPING_STONES.ticks - offset / STONE_SPACING * TICKS_PER_STONE;
	}

	/** Whether the player can be on this tile while the character hops along the AFK row by itself. */
	public static boolean isOnStoneRow(WorldPoint point)
	{
		WorldPoint first = STEPPING_STONES.startPoint;
		return point != null && point.getPlane() == first.getPlane() && point.getY() == first.getY()
			&& point.getX() >= first.getX() && point.getX() <= STONES_END_X;
	}

	@Override
	public String toString()
	{
		return displayName;
	}
}
