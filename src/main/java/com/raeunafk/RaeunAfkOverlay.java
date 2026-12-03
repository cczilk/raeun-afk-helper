package com.raeunafk;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** The dark screen with the countdown. Fades in and out. */
public class RaeunAfkOverlay extends Overlay
{
	private final Client client;
	private final RaeunAfkPlugin plugin;
	private final RaeunAfkConfig config;

	// fade state
	private float alpha;
	private long lastFrameMs = -1;

	// what was last shown, so the text stays readable while fading out
	private String sectionName = "";
	private int lastSeconds;
	private float lastFraction;

	@Inject
	private RaeunAfkOverlay(Client client, RaeunAfkPlugin plugin, RaeunAfkConfig config)
	{
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ALWAYS_ON_TOP);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		long now = System.currentTimeMillis();
		long dt = lastFrameMs < 0 ? 0 : Math.min(now - lastFrameMs, 200);
		lastFrameMs = now;

		int ticks = plugin.ticksRemaining();
		boolean show = ticks >= 0;

		if (show)
		{
			Section section = plugin.getActiveSection();
			sectionName = section == null ? "" : section.getDisplayName();
			lastSeconds = (int) Math.ceil(ticks * 0.6);
			lastFraction = Math.min(1f, (float) ticks / plugin.getVisibleTotalTicks());
		}

		int fade = config.fadeMs();
		if (fade <= 0)
		{
			alpha = show ? 1f : 0f;
		}
		else
		{
			float step = dt / (float) fade;
			alpha = show ? Math.min(1f, alpha + step) : Math.max(0f, alpha - step);
		}

		if (alpha <= 0f)
		{
			return null;
		}

		int w = client.getCanvasWidth();
		int h = client.getCanvasHeight();

		Composite oldComposite = g.getComposite();
		g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));

		g.setColor(config.overlayColor());
		g.fillRect(0, 0, w, h);

		if (config.showTimer())
		{
			drawContent(g, w, h);
		}

		g.setComposite(oldComposite);
		return null;
	}

	private void drawContent(Graphics2D g, int w, int h)
	{
		float size = config.textSize() > 0 ? config.textSize() : Math.max(24f, h / 14f);
		Font base = g.getFont();

		int y;
		switch (config.textPosition())
		{
			case TOP:
				y = h / 5;
				break;
			case BOTTOM:
				y = h * 4 / 5;
				break;
			default:
				y = h / 2;
				break;
		}

		if (config.showSectionName() && !sectionName.isEmpty())
		{
			g.setFont(base.deriveFont(Font.BOLD, size * 0.5f));
			drawCentered(g, sectionName, w, y - (int) (size * 0.9f));
		}

		g.setFont(base.deriveFont(Font.BOLD, size));
		drawCentered(g, lastSeconds + "s remaining", w, y);

		if (config.showProgressBar())
		{
			int barW = w / 3;
			int barH = Math.max(8, (int) (size * 0.25f));
			int x = (w - barW) / 2;
			int barY = y + (int) (size * 0.4f);

			Color text = config.textColor();
			g.setColor(new Color(text.getRed(), text.getGreen(), text.getBlue(), 70));
			g.fillRect(x, barY, barW, barH);
			g.setColor(text);
			g.fillRect(x, barY, (int) (barW * lastFraction), barH);
		}
	}

	private void drawCentered(Graphics2D g, String text, int w, int y)
	{
		FontMetrics fm = g.getFontMetrics();
		int x = (w - fm.stringWidth(text)) / 2;

		g.setColor(new Color(0, 0, 0, 200));
		g.drawString(text, x + 2, y + 2);
		g.setColor(config.textColor());
		g.drawString(text, x, y);
	}
}
