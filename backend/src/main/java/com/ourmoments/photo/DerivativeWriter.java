package com.ourmoments.photo;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

public final class DerivativeWriter {

    private DerivativeWriter() {
    }

    public static Decoded write(Path original, ImageKinds kind, Integer orientation, Path preview, Path thumbnail) throws IOException {
        Files.createDirectories(preview.getParent());
        Files.createDirectories(thumbnail.getParent());
        if (kind == ImageKinds.HEIC) {
            runVips(original, preview, "1920");
            runVips(original, thumbnail, "480");
            BufferedImage previewImage = ImageIO.read(preview.toFile());
            if (previewImage == null) {
                throw new IOException("HEIC_DECODE_FAILED");
            }
            return new Decoded(previewImage.getWidth(), previewImage.getHeight());
        }
        BufferedImage source = ImageIO.read(original.toFile());
        if (source == null) {
            throw new IOException("DECODE_FAILED");
        }
        BufferedImage upright = orient(source, orientation == null ? 1 : orientation);
        writeJpeg(scale(upright, 1920), preview, 0.82f);
        writeWebp(scale(upright, 480), thumbnail);
        return new Decoded(upright.getWidth(), upright.getHeight());
    }

    private static void runVips(Path input, Path output, String edge) throws IOException {
        Process process;
        try {
            process = new ProcessBuilder("vips", "thumbnail", input.toString(), output.toString(), edge)
                    .redirectErrorStream(true)
                    .start();
        } catch (IOException exception) {
            throw new IOException("HEIC_ENCODER_UNAVAILABLE");
        }
        try {
            if (process.waitFor() != 0 || !Files.isRegularFile(output)) {
                throw new IOException("HEIC_DECODE_FAILED");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("HEIC_DECODE_FAILED");
        }
    }

    static BufferedImage orient(BufferedImage source, int orientation) {
        int width = source.getWidth();
        int height = source.getHeight();
        AffineTransform transform = new AffineTransform();
        int targetWidth = width;
        int targetHeight = height;
        switch (orientation) {
            case 2 -> transform.scale(-1, 1);
            case 3 -> transform.rotate(Math.PI, width / 2.0, height / 2.0);
            case 6 -> {
                targetWidth = height;
                targetHeight = width;
                transform.translate(height, 0);
                transform.rotate(Math.PI / 2);
            }
            case 8 -> {
                targetWidth = height;
                targetHeight = width;
                transform.translate(0, width);
                transform.rotate(-Math.PI / 2);
            }
            default -> {
                return source;
            }
        }
        BufferedImage rotated = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = rotated.createGraphics();
        graphics.drawImage(source, transform, null);
        graphics.dispose();
        return rotated;
    }

    static BufferedImage scale(BufferedImage source, int longEdge) {
        int width = source.getWidth();
        int height = source.getHeight();
        int longest = Math.max(width, height);
        if (longest <= longEdge) {
            return source;
        }
        double ratio = longEdge / (double) longest;
        int targetWidth = Math.max(1, (int) Math.round(width * ratio));
        int targetHeight = Math.max(1, (int) Math.round(height * ratio));
        BufferedImage scaled = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null);
        graphics.dispose();
        return scaled;
    }

    private static void writeJpeg(BufferedImage image, Path path, float quality) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(quality);
        try (OutputStream output = Files.newOutputStream(path); ImageOutputStream stream = ImageIO.createImageOutputStream(output)) {
            writer.setOutput(stream);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
    }

    private static void writeWebp(BufferedImage image, Path path) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("webp");
        if (!writers.hasNext()) {
            throw new IOException("WEBP_ENCODER_UNAVAILABLE");
        }
        ImageWriter writer = writers.next();
        try (OutputStream output = Files.newOutputStream(path); ImageOutputStream stream = ImageIO.createImageOutputStream(output)) {
            writer.setOutput(stream);
            writer.write(null, new IIOImage(image, null, null), writer.getDefaultWriteParam());
        } finally {
            writer.dispose();
        }
    }

    public record Decoded(int width, int height) {
    }
}
