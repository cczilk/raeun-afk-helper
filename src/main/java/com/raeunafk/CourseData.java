package com.raeunafk;

import java.util.Set;

/**
 * Object ids and other constants for the Prison of Raeun course.
 * Ids marked "Hampo" come from https://github.com/Hampo/prison-of-raeun-afk (BSD-2-Clause).
 */
public final class CourseData
{
	private CourseData()
	{
	}

	/** The reward chest (option "Open"). */
	public static final int CHEST_ID = 63481;

	/** The final gap after the chest. Pushed down the menu until the chest is opened. */
	public static final int FINAL_JUMP_ID = 63583;

	/** Game varbit that is non-zero once the reward chest has been opened (Hampo). */
	public static final int CHEST_OPENED_VARBIT = 16914;

	/**
	 * Range of ids of the stepping stones, whose look depends on safe / dangerous (Hampo).
	 * Since the 9 December 2026 game update these are clicked directly; the separate click box
	 * object (63595) is gone.
	 */
	public static final int FIRST_STONE_ID = 63486;
	public static final int LAST_STONE_ID = 63569;

	/** What a stepping stone turns into when it is safe to jump on (Hampo). */
	public static final int SAFE_STONE_ID = 63484;

	/** Manual-click obstacles that get the obstacle highlight (object ids). */
	public static final Set<Integer> HIGHLIGHT_IDS = Set.of(
		63596,  // first pillars (large click box)
		63572,  // gap after first pillars
		63928, 63930, 63931,  // ship gaps before Wall 2 (63574 - 63576 before the 9 December 2026 update)
		63932, 63933, 63934   // ship gaps after Wall 2 (63578 - 63580 before the 9 December 2026 update)
	);

	public static boolean isSteppingStone(int objectId)
	{
		return objectId >= FIRST_STONE_ID && objectId <= LAST_STONE_ID;
	}

	/** World regions that make up the course (Hampo). */
	public static final Set<Integer> REGION_IDS = Set.of(
		10659, 10660, 10915, 10916, 10917, 11172
	);
}
