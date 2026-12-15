package com.raeunafk;

import java.util.HashMap;
import java.util.Map;
import net.runelite.api.coords.WorldPoint;

/**
 * Landing tiles of the jumps that carry on by themselves into one of the sections. The game doesn't
 * mark the player as busy until the section itself starts, so these are recognised by where the
 * player lands.
 *
 * Tiles and tick counts come from the open-source "Prison of Raeun AFK" plugin
 * by Hampo and D4nders (BSD-2-Clause), https://github.com/Hampo/prison-of-raeun-afk
 */
public enum AutoJump
{
	// the ledge at the start: the character carries on over the first shipwreck
	START_PLATFORM(Section.SHIPWRECK, new WorldPoint(2723, 10490, 0), 27, 27, 10),

	// the shipwrecks before Wall 2
	NE_SHIP_GAP_1(Section.WALL_2, new WorldPoint(2754, 10550, 0), 60, 60, 8),
	NE_SHIP_GAP_2(Section.WALL_2, new WorldPoint(2748, 10552, 0), 53, 60, 8),
	NE_SHIP_GAP_3(Section.WALL_2, new WorldPoint(2747, 10557, 0), 46, 60, 8),

	// the shipwrecks after Wall 2
	NW_SHIP_GAP_1(Section.SHIPWRECKS, new WorldPoint(2715, 10556, 0), 62, 62, 8),
	NW_SHIP_GAP_2(Section.SHIPWRECKS, new WorldPoint(2714, 10551, 0), 55, 62, 8),
	NW_SHIP_GAP_3(Section.SHIPWRECKS, new WorldPoint(2708, 10549, 0), 48, 62, 8);

	private static final Map<WorldPoint, AutoJump> BY_LANDING_POINT = new HashMap<>();

	static
	{
		for (AutoJump jump : values())
		{
			BY_LANDING_POINT.put(jump.landingPoint, jump);
		}
	}

	private final Section section;
	private final WorldPoint landingPoint;
	private final int ticksRemaining;
	private final int totalTicks;
	private final int maxStepTicks;

	AutoJump(Section section, WorldPoint landingPoint, int ticksRemaining, int totalTicks, int maxStepTicks)
	{
		this.section = section;
		this.landingPoint = landingPoint;
		this.ticksRemaining = ticksRemaining;
		this.totalTicks = totalTicks;
		this.maxStepTicks = maxStepTicks;
	}

	/** The section these jumps lead into. */
	public Section getSection()
	{
		return section;
	}

	/** Ticks from landing here until the end of the section. */
	public int getTicksRemaining()
	{
		return ticksRemaining;
	}

	/** Ticks from the first jump until the end of the section. */
	public int getTotalTicks()
	{
		return totalTicks;
	}

	/** If nothing has happened this many ticks after landing, the character isn't carrying on. */
	public int getMaxStepTicks()
	{
		return maxStepTicks;
	}

	public static AutoJump byLandingPoint(WorldPoint point)
	{
		return BY_LANDING_POINT.get(point);
	}

	/** Whether the player can be on this tile while carrying on from here into the section. */
	public boolean isOnPath(WorldPoint point)
	{
		if (point == null)
		{
			return false;
		}

		if (this == START_PLATFORM)
		{
			// the character walks across the platform before the next jump
			return point.getPlane() == 0
				&& point.getX() >= 2723 && point.getX() <= 2727
				&& point.getY() >= 10490 && point.getY() <= 10496;
		}

		if (Section.byStartPoint(point) == section)
		{
			return true;
		}
		AutoJump jump = byLandingPoint(point);
		return jump != null && jump.section == section;
	}
}
