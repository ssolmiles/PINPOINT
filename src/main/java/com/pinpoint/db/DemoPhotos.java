package com.pinpoint.db;

import com.pinpoint.model.Category;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;

/**
 * Draws simple illustrations for the sample reports, so demo reports carry photo evidence like real ones
 * (QA: no Verified report without a photo). Each picture is captioned "Sample illustration" so it is never
 * mistaken for a real photo.
 */
final class DemoPhotos {
    private static final int W = 800;
    private static final int H = 560;

    private DemoPhotos() { }

    static byte[] png(Category category, long seed) {
        System.setProperty("java.awt.headless", "true");
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Random rnd = new Random(seed);

        // Sky and ground, shared by every scene.
        g.setPaint(new GradientPaint(0, 0, new Color(0xBFD9EA), 0, 220, new Color(0xE8F1EC)));
        g.fillRect(0, 0, W, 230);
        g.setColor(new Color(0x7E9C84));
        g.fillRect(0, 210, W, 30);
        switch (category) {
            case ROAD -> road(g, rnd, true);
            case DRAINAGE -> drainage(g, rnd);
            case STREETLIGHT -> streetlight(g);
            case OBSTRUCTION -> garbage(g, rnd);
            case MANHOLE -> manhole(g);
            case SIDEWALK -> sidewalk(g, rnd);
            case FIRE, BIOLOGICAL, ELECTRICAL, ROAD_SIGNAGE, TRAFFIC_SIGNAL, VEHICLE_SAFETY, OTHER -> road(g, rnd, false);
        }
        caption(g);
        g.dispose();
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not draw a sample photo", e);
        }
    }

    /** The same scene after the repair, for sample proof photos: a clean surface and a green check. */
    static byte[] fixedPng(Category category, long seed) {
        System.setProperty("java.awt.headless", "true");
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Random rnd = new Random(seed);
        g.setPaint(new GradientPaint(0, 0, new Color(0xBFD9EA), 0, 220, new Color(0xE8F1EC)));
        g.fillRect(0, 0, W, 230);
        g.setColor(new Color(0x7E9C84));
        g.fillRect(0, 210, W, 30);
        switch (category) {
            case SIDEWALK -> {
                g.setColor(new Color(0xD6D1C7));
                g.fillRect(0, 240, W, H - 240);
                g.setColor(new Color(0xB9B4AA));
                g.setStroke(new BasicStroke(4));
                for (int x = 0; x < W; x += 120) g.drawLine(x, 240, x - 80, H);
                for (int y = 300; y < H; y += 80) g.drawLine(0, y, W, y);
            }
            case STREETLIGHT -> {
                g.setColor(new Color(0x2B3A4A));
                g.fillRect(0, 0, W, 240);
                g.setColor(new Color(0x5B5F63));
                g.fillRect(0, 240, W, H - 240);
                g.setColor(new Color(255, 236, 150, 90));
                g.fillPolygon(new Polygon(new int[] {500, 560, 700, 360}, new int[] {96, 96, 520, 520}, 4));
                g.setColor(new Color(0x3B3F44));
                g.fillRect(380, 60, 20, 400);
                g.fillRect(380, 60, 150, 14);
                g.setColor(new Color(0xFFE58A));
                g.fillRoundRect(490, 70, 70, 26, 10, 10);
            }
            case OBSTRUCTION -> {
                g.setColor(new Color(0xC2BDB3));
                g.fillRect(0, 240, W, H - 240);
            }
            default -> asphalt(g, rnd);
        }
        g.setColor(new Color(0x2E7D32));
        g.fill(new Ellipse2D.Double(W - 130, 30, 96, 96));
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(12, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawPolyline(new int[] {W - 106, W - 88, W - 56}, new int[] {80, 98, 60}, 3);
        g.setColor(new Color(0, 0, 0, 150));
        g.fillRoundRect(16, H - 52, 360, 36, 12, 12);
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
        g.drawString("Sample illustration · after repair", 32, H - 28);
        g.dispose();
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not draw a sample photo", e);
        }
    }

    private static void asphalt(Graphics2D g, Random rnd) {
        g.setColor(new Color(0x5B5F63));
        g.fillRect(0, 240, W, H - 240);
        g.setColor(new Color(0x4C5054));
        for (int i = 0; i < 400; i++) g.fillRect(rnd.nextInt(W), 240 + rnd.nextInt(H - 240), 3, 3);
        g.setColor(new Color(0xF2F2F2));
        g.setStroke(new BasicStroke(10));
        for (int x = 20; x < W; x += 140) g.drawLine(x, 420, x + 70, 420);
    }

    private static void road(Graphics2D g, Random rnd, boolean pothole) {
        asphalt(g, rnd);
        if (pothole) {
            g.setColor(new Color(0x2E3134));
            g.fill(new Ellipse2D.Double(260, 300, 280, 110));
            g.setColor(new Color(0x6F8FA6));
            g.fill(new Ellipse2D.Double(300, 330, 180, 55));
        } else {
            g.setColor(new Color(0x8B5A2B));
            g.fillRect(300, 300, 220, 60);
            g.setColor(new Color(0x6B4421));
            g.fillRect(320, 280, 30, 90);
            g.fillRect(470, 280, 30, 90);
        }
    }

    private static void drainage(Graphics2D g, Random rnd) {
        asphalt(g, rnd);
        g.setColor(new Color(150, 120, 80, 200));
        g.fill(new Ellipse2D.Double(80, 300, 640, 200));
        g.setColor(new Color(0x3A3D40));
        g.fillRect(340, 250, 120, 40);
        g.setColor(new Color(0x9AA0A6));
        for (int x = 345; x < 460; x += 16) g.fillRect(x, 255, 8, 30);
        g.setColor(Color.WHITE);
        for (int i = 0; i < 8; i++) g.fillRect(200 + rnd.nextInt(400), 340 + rnd.nextInt(120), 24, 10);
    }

    private static void streetlight(Graphics2D g) {
        g.setColor(new Color(0x2B3A4A));
        g.fillRect(0, 0, W, 240);
        g.setColor(new Color(0x5B5F63));
        g.fillRect(0, 240, W, H - 240);
        g.setColor(new Color(0x3B3F44));
        g.fillRect(380, 60, 20, 400);
        g.fillRect(380, 60, 150, 14);
        g.setColor(new Color(0x6B6F74));
        g.fillRoundRect(490, 70, 70, 26, 10, 10);
        g.setColor(new Color(0xC62828));
        g.setStroke(new BasicStroke(8));
        g.drawLine(500, 110, 550, 150);
        g.drawLine(550, 110, 500, 150);
    }

    private static void garbage(Graphics2D g, Random rnd) {
        g.setColor(new Color(0xB9B4AA));
        g.fillRect(0, 240, W, H - 240);
        Color[] bags = {new Color(0x2E3134), new Color(0x1F5F99), new Color(0x3B7D3A), new Color(0xD7D2C8)};
        for (int i = 0; i < 9; i++) {
            g.setColor(bags[rnd.nextInt(bags.length)]);
            int x = 150 + rnd.nextInt(460);
            int y = 290 + rnd.nextInt(140);
            g.fill(new Ellipse2D.Double(x, y, 110 + rnd.nextInt(40), 90 + rnd.nextInt(30)));
        }
    }

    private static void manhole(Graphics2D g) {
        g.setColor(new Color(0x5B5F63));
        g.fillRect(0, 240, W, H - 240);
        g.setColor(new Color(0x1C1E20));
        g.fill(new Ellipse2D.Double(270, 320, 260, 120));
        g.setColor(new Color(0x6E4B2A));
        g.setStroke(new BasicStroke(10));
        g.drawLine(250, 300, 560, 460);
        g.setColor(new Color(0xF2B705));
        g.fillPolygon(new Polygon(new int[] {600, 650, 700}, new int[] {470, 380, 470}, 3));
    }

    private static void sidewalk(Graphics2D g, Random rnd) {
        g.setColor(new Color(0xC9C4BA));
        g.fillRect(0, 240, W, H - 240);
        g.setColor(new Color(0xA9A49A));
        g.setStroke(new BasicStroke(4));
        for (int x = 0; x < W; x += 120) g.drawLine(x, 240, x - 80, H);
        for (int y = 300; y < H; y += 80) g.drawLine(0, y, W, y);
        g.setColor(new Color(0x3B3F44));
        g.setStroke(new BasicStroke(6));
        int x = 300;
        int y = 260;
        for (int i = 0; i < 8; i++) {
            int nx = x + 20 + rnd.nextInt(30);
            int ny = y + 25 + rnd.nextInt(15);
            g.drawLine(x, y, nx, ny);
            x = nx;
            y = ny;
        }
    }

    private static void caption(Graphics2D g) {
        g.setColor(new Color(0, 0, 0, 150));
        g.fillRoundRect(16, H - 52, 240, 36, 12, 12);
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
        g.drawString("Sample illustration", 32, H - 28);
    }
}
