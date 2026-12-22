package com.sanguine;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class ScreenshotTest
{
	private static String sizeAsJpeg(int width, int height) throws IOException
	{
		var bytes = Screenshot.jpeg(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB));
		assertEquals("a JPEG", 0xffd8, ((bytes[0] & 0xff) << 8) | (bytes[1] & 0xff));
		var jpeg = ImageIO.read(new ByteArrayInputStream(bytes));
		return jpeg.getWidth() + "x" + jpeg.getHeight();
	}

	@Test
	public void aFrameIsEncodedAtItsOwnSize() throws IOException
	{
		assertEquals("765x503", sizeAsJpeg(765, 503));
	}

	@Test
	public void aLargeFrameIsScaledDownByItsLongerSide() throws IOException
	{
		assertEquals("1920x1080", sizeAsJpeg(3840, 2160));
		assertEquals("1080x1920", sizeAsJpeg(2160, 3840));
	}
}
