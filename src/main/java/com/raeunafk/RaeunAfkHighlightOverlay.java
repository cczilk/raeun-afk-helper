package com.raeunafk;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Shape;
import javax.inject.Inject;
import net.runelite.api.TileObject;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.util.ColorUtil;

/** Tints the manual obstacles, the reward chest and the safe stepping stones. */
public class RaeunAfkHighlightOverlay extends Overlay
{
	private final RaeunAfkPlugin plugin;
	private final RaeunAfkConfig config;

	@Inject
	private RaeunAfkHighlightOverlay(RaeunAfkPlugin plugin, RaeunAfkConfig config)
	{
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		if (config.highlightObstacles())
		{
			Color color = config.highlightColor();
			for (TileObject object : plugin.getObstacles())
			{
				draw(g, object, color);
			}
		}

		// once the chest has been looted there is nothing left to highlight
		if (config.highlightChest() && !plugin.chestOpened())
		{
			Color color = config.chestColor();
			for (TileObject object : plugin.getChests())
			{
				draw(g, object, color);
			}
		}

		if (config.highlightSafeStones())
		{
			Color color = config.safeStoneColor();
			for (TileObject clickbox : plugin.getStoneClickboxes())
			{
				if (plugin.isSafeStone(clickbox.getWorldLocation()))
				{
					draw(g, clickbox, color);
				}
			}
		}
		return null;
	}

	private void draw(Graphics2D g, TileObject object, Color color)
	{
		Shape box = object.getClickbox();
		if (box == null)
		{
			return;
		}
		g.setColor(color);
		g.fill(box);
		g.setColor(ColorUtil.colorWithAlpha(color, 255));
		g.draw(box);
	}
}
