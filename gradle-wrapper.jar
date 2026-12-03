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
	SHIPWRECK("Shipwreck", 19, new WorldPoint(2727, 10496, 0)),
	STEPPING_STONES("Stepping stones", 46, new WorldPoint(2733, 10512, 0)),
	WALL_1("Wall 1", 41, new WorldPoint(2760, 10514, 0)),
	WALL_2("Wall 2", 39, new WorldPoint(2747, 10561, 0)),
	SHIPWRECKS("Shipwrecks", 41, new WorldPoint(2705, 10553, 0)),
	WALL_3("Wall 3", 53, new WorldPoint(2680, 10547, 0)),
	END("End", 59, new WorldPoint(2691, 10506, 0));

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

	Section(String displayName, int ticks, WorldPoint startPoint)
	{
		this.displayName = displayName;
		this.ticks = ticks;
		this.startPoint = startPoint;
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

	/** The section that starts when the player is standing on this tile, or null. */
	public static Section byStartPoint(WorldPoint point)
	{
		return BY_START_POINT.get(point);
	}

	@Override
	public String toString()
	{
		return displayName;
	}
}
