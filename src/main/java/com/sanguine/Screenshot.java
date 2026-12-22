package com.sanguine;

import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

final class Screenshot
{
	/** A larger frame is scaled down until its longer side is this. */
	static final int MAX_SIDE = 1920;

	private Screenshot()
	{
	}

	static byte[] jpeg(Image frame) throws IOException
	{
		var width = frame.getWidth(null);
		var height = frame.getHeight(null);
		var scale = Math.min(1.0, (double) MAX_SIDE / Math.max(width, height));
		// JPEG has no alpha channel
		var rgb = new BufferedImage((int) Math.round(width * scale), (int) Math.round(height * scale), BufferedImage.TYPE_INT_RGB);
		var graphics = rgb.createGraphics();
		graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		graphics.drawImage(frame, 0, 0, rgb.getWidth(), rgb.getHeight(), null);
		graphics.dispose();
		var jpeg = new ByteArrayOutputStream();
		if (!ImageIO.write(rgb, "jpg", jpeg))
		{
			throw new IOException("No JPEG writer");
		}
		return jpeg.toByteArray();
	}
}
