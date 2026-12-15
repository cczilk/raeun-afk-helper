package com.raeunafk;

import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class SectionTest
{
	private static WorldPoint at(int x, int y)
	{
		return new WorldPoint(x, y, 0);
	}

	@Test
	public void stonesCountDownFiveTicksAtATime()
	{
		assertEquals(46, Section.stoneTicksRemaining(at(2733, 10512)));
		assertEquals(41, Section.stoneTicksRemaining(at(2735, 10512)));
		assertEquals(6, Section.stoneTicksRemaining(at(2749, 10512)));
	}

	@Test
	public void tilesOutsideTheAfkRowAreNotStones()
	{
		assertEquals(-1, Section.stoneTicksRemaining(null));
		assertEquals(-1, Section.stoneTicksRemaining(at(2731, 10512)));
		assertEquals(-1, Section.stoneTicksRemaining(at(2734, 10512)));
		assertEquals(-1, Section.stoneTicksRemaining(at(2751, 10512)));
		assertEquals(-1, Section.stoneTicksRemaining(at(2733, 10514)));
		assertEquals(-1, Section.stoneTicksRemaining(new WorldPoint(2733, 10512, 1)));
	}

	@Test
	public void shipGapsLeadIntoTheRightSection()
	{
		assertEquals(Section.WALL_2, AutoJump.byLandingPoint(at(2754, 10550)).getSection());
		assertEquals(Section.SHIPWRECKS, AutoJump.byLandingPoint(at(2715, 10556)).getSection());
	}

	@Test
	public void startPlatformLeadsIntoTheFirstShipwreck()
	{
		assertEquals(Section.SHIPWRECK, AutoJump.byLandingPoint(at(2723, 10490)).getSection());
		assertNull(AutoJump.byLandingPoint(at(2720, 10490)));
		assertTrue(AutoJump.START_PLATFORM.isOnPath(at(2725, 10491)));
		assertTrue(AutoJump.START_PLATFORM.isOnPath(at(2727, 10496)));
		assertFalse(AutoJump.START_PLATFORM.isOnPath(at(2723, 10489)));
	}

	@Test
	public void firstShipwreckAndWallsOneAndThreeLiftLater()
	{
		assertEquals(2, Section.SHIPWRECK.getLeadTicks(3));
		assertEquals(2, Section.WALL_1.getLeadTicks(3));
		assertEquals(2, Section.WALL_3.getLeadTicks(3));
		assertEquals(0, Section.WALL_1.getLeadTicks(0));
		for (Section section : new Section[]{Section.STEPPING_STONES, Section.WALL_2, Section.SHIPWRECKS, Section.END})
		{
			assertEquals(section.name(), 3, section.getLeadTicks(3));
		}
	}

	@Test
	public void everyAutoJumpIsLongerThanItsSection()
	{
		for (AutoJump jump : AutoJump.values())
		{
			assertTrue(jump.name(), jump.getTicksRemaining() > jump.getSection().getTicks());
			assertTrue(jump.name(), jump.getTicksRemaining() <= jump.getTotalTicks());
		}
	}

	@Test
	public void pathCoversTheNextJumpAndTheSectionStart()
	{
		assertTrue(AutoJump.NE_SHIP_GAP_1.isOnPath(at(2754, 10550)));
		assertTrue(AutoJump.NE_SHIP_GAP_1.isOnPath(at(2748, 10552)));
		assertTrue(AutoJump.NE_SHIP_GAP_3.isOnPath(at(2747, 10561)));
		assertTrue(AutoJump.NW_SHIP_GAP_3.isOnPath(at(2705, 10553)));
	}

	@Test
	public void leavingThePathIsNoticed()
	{
		assertFalse(AutoJump.NE_SHIP_GAP_3.isOnPath(at(2745, 10558)));
		assertFalse(AutoJump.NE_SHIP_GAP_3.isOnPath(at(2715, 10556)));
		assertFalse(AutoJump.NW_SHIP_GAP_3.isOnPath(null));
	}

	@Test
	public void steppingStoneIdsCoverAllStones()
	{
		assertTrue(CourseData.isSteppingStone(63486));
		assertTrue(CourseData.isSteppingStone(63569));
		assertFalse(CourseData.isSteppingStone(63484));
		assertFalse(CourseData.isSteppingStone(63570));
	}
}
