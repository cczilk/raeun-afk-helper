package com.raeunafk;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

/** Small panel with laps, lap times, Agility XP per hour and sunken treasure. */
public class RaeunAfkStatsPanel extends OverlayPanel
{
	private final RaeunAfkPlugin plugin;
	private final RaeunAfkConfig config;

	@Inject
	private RaeunAfkStatsPanel(RaeunAfkPlugin plugin, RaeunAfkConfig config)
	{
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.TOP_LEFT);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.showLapTracker() || !plugin.insidePrison() || !plugin.hasStats())
		{
			return null;
		}

		panelComponent.getChildren().clear();
		panelComponent.getChildren().add(TitleComponent.builder()
			.text("Prison of Raeun")
			.color(Color.GREEN)
			.build());

		line("Laps", String.valueOf(plugin.getLaps()));
		line("Last lap", formatTime(plugin.getLastLapSeconds()));
		line("Best lap", formatTime(plugin.getBestLapSeconds()));

		line("Agility xp", String.format("%,d", plugin.getAgilityXpGained()));

		long xpPerHour = plugin.getAgilityXpPerHour();
		line("Agility xp/hr", xpPerHour < 0 ? "-" : String.format("%,d", xpPerHour));

		long treasurePerHour = plugin.getTreasurePerHour();
		String treasure = String.valueOf(plugin.getTreasureGained());
		if (treasurePerHour >= 0)
		{
			treasure += " (" + treasurePerHour + "/hr)";
		}
		line("Sunken treasure", treasure);

		return super.render(graphics);
	}

	private void line(String left, String right)
	{
		panelComponent.getChildren().add(LineComponent.builder()
			.left(left)
			.right(right)
			.build());
	}

	private static String formatTime(double seconds)
	{
		if (seconds < 0)
		{
			return "-";
		}
		int total = (int) Math.round(seconds);
		return String.format("%d:%02d", total / 60, total % 60);
	}
}
