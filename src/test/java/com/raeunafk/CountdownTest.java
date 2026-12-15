package com.raeunafk;

import java.util.EnumSet;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.Notifier;
import net.runelite.client.config.Notification;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Plays the events of the course to the plugin, tick by tick, and checks when the screen is dark. */
@RunWith(MockitoJUnitRunner.class)
public class CountdownTest
{
	private static final int LEAD = 3;
	private static final WorldPoint AWAY = new WorldPoint(3200, 3200, 0);

	@Mock
	private Client client;

	@Mock
	private Player player;

	@Mock
	private Notifier notifier;

	@Mock
	private RaeunAfkConfig config;

	@InjectMocks
	private RaeunAfkPlugin plugin;

	private int tick = 100;
	private WorldPoint location = new WorldPoint(2720, 10490, 0);
	private int animation = -1;

	@Before
	public void setUp()
	{
		lenient().when(client.getTickCount()).thenAnswer(i -> tick);
		lenient().when(client.getLocalPlayer()).thenReturn(player);
		lenient().when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		lenient().when(player.getWorldLocation()).thenAnswer(i -> location);
		lenient().when(player.getAnimation()).thenAnswer(i -> animation);

		lenient().when(config.enabled()).thenReturn(true);
		lenient().when(config.enabledSections()).thenReturn(EnumSet.allOf(Section.class));
		lenient().when(config.leadTicks()).thenReturn(LEAD);
		lenient().when(config.sectionEndNotification()).thenReturn(Notification.OFF);
	}

	private static WorldPoint at(int x, int y)
	{
		return new WorldPoint(x, y, 0);
	}

	private boolean dark()
	{
		return plugin.ticksRemaining() > 0;
	}

	/** RuneLite raises the tick count after the events of the tick. */
	private void endTick()
	{
		plugin.onGameTick(new GameTick());
		tick++;
	}

	private void busy(int value)
	{
		VarbitChanged event = new VarbitChanged();
		event.setVarbitId(VarbitID.BUSY);
		event.setValue(value);
		plugin.onVarbitChanged(event);
	}

	private void animate(int id)
	{
		animation = id;
		AnimationChanged event = new AnimationChanged();
		event.setActor(player);
		plugin.onAnimationChanged(event);
	}

	private void jumpTo(WorldPoint landing, int landingAnimation)
	{
		animate(AnimationID.HUMAN_YAMA_SHORTJUMP02);
		location = landing;
		animate(landingAnimation);
	}

	private void state(GameState state)
	{
		GameStateChanged event = new GameStateChanged();
		event.setGameState(state);
		plugin.onGameStateChanged(event);
	}

	/** Passes this many ticks and returns how many of them were dark. */
	private int darkTicks(int ticks)
	{
		int dark = 0;
		for (int i = 0; i < ticks; i++)
		{
			endTick();
			if (dark())
			{
				dark++;
			}
		}
		return dark;
	}

	private void verifyCompleted(int times)
	{
		verify(notifier, times(times)).notify(any(Notification.class), anyString());
	}

	@Test
	public void wallLiftsExactlyTheConfiguredTicksEarly()
	{
		location = at(2747, 10561);
		busy(1);
		assertEquals(Section.WALL_2.getTicks() - LEAD, darkTicks(Section.WALL_2.getTicks()));
		busy(0);
		verifyCompleted(1);
	}

	@Test
	public void wallsWithAWaitLiftOneTickLater()
	{
		location = at(2760, 10514);
		busy(1);
		assertEquals(Section.WALL_1.getTicks() - LEAD + 1, darkTicks(Section.WALL_1.getTicks()));
	}

	@Test
	public void noLeadStaysDarkUntilTheEnd()
	{
		when(config.leadTicks()).thenReturn(0);
		location = at(2747, 10561);
		busy(1);
		assertEquals(Section.WALL_2.getTicks(), darkTicks(Section.WALL_2.getTicks()));
		busy(0);
		assertFalse(dark());
	}

	@Test
	public void mapLoadDoesNotEndTheCountdown()
	{
		location = at(2680, 10547);
		busy(1);
		darkTicks(10);
		state(GameState.LOADING);
		state(GameState.LOGGED_IN);
		assertTrue(dark());
	}

	@Test
	public void loggingOutEndsTheCountdown()
	{
		location = at(2680, 10547);
		busy(1);
		darkTicks(10);
		state(GameState.LOGIN_SCREEN);
		assertFalse(dark());
	}

	@Test
	public void startPlatformRunsOnIntoTheFirstShipwreck()
	{
		jumpTo(at(2723, 10490), AnimationID.POR_HUMAN_LAND_120);
		int dark = darkTicks(4);
		location = at(2727, 10496);
		dark += darkTicks(4);
		busy(1);
		dark += darkTicks(Section.SHIPWRECK.getTicks());
		busy(0);
		assertEquals(27 - LEAD + 1, dark);
		verifyCompleted(1);
	}

	@Test
	public void walkingOffTheStartPlatformLifts()
	{
		jumpTo(at(2723, 10490), AnimationID.POR_HUMAN_LAND_120);
		assertEquals(3, darkTicks(3));
		location = at(2720, 10490);
		assertEquals(0, darkTicks(1));
	}

	@Test
	public void stonesStayDarkAllTheWayAcross()
	{
		int dark = 0;
		for (int x = 2733; x <= 2749; x += 2)
		{
			jumpTo(at(x, 10512), AnimationID.POR_HUMAN_LAND_150);
			dark += darkTicks(x == 2749 ? 6 : 5);
		}
		assertEquals(Section.STEPPING_STONES.getTicks() - LEAD, dark);
		animate(AnimationID.HUMAN_YAMA_SHORTJUMP02);
		location = at(2752, 10512);
		endTick();
		animate(-1);
		verifyCompleted(1);
	}

	@Test
	public void teleportingOffTheStonesLiftsStraightAway()
	{
		jumpTo(at(2733, 10512), AnimationID.POR_HUMAN_LAND_150);
		assertEquals(4, darkTicks(4));
		location = AWAY;
		assertEquals(0, darkTicks(30));
		verify(notifier, never()).notify(any(Notification.class), anyString());
	}

	@Test
	public void stoppingOnAStoneLifts()
	{
		jumpTo(at(2733, 10512), AnimationID.POR_HUMAN_LAND_150);
		assertTrue(darkTicks(40) <= 10);
		verify(notifier, never()).notify(any(Notification.class), anyString());
	}

	@Test
	public void steppingOffTheRowLifts()
	{
		jumpTo(at(2735, 10512), AnimationID.POR_HUMAN_LAND_150);
		darkTicks(2);
		location = at(2735, 10514);
		assertEquals(0, darkTicks(1));
	}
}
