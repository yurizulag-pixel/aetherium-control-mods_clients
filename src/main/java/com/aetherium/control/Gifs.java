package com.aetherium.control;

import org.w3c.dom.Node;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Convierte un GIF en una sola imagen PNG con sus cuadros en cuadrícula, que el cliente anima. */
final class Gifs {
    static final int MAX_INPUT_BYTES = 16 * 1024 * 1024;
    private static final int MAX_FRAMES = 32;
    private static final int MAX_SOURCE_FRAMES = 1000;
    private static final int MAX_SIDE = 2048;

    /** delay: milisegundos que dura cada cuadro. */
    record Sheet(byte[] png, int frames, int columns, int delay) {}

    private record Cached(long size, long modified, int maxBytes, Sheet sheet) {}

    /** Conversiones hechas, para no repetirlas en cada recarga si el GIF no cambió. */
    private static final Map<String, Cached> CACHE = new HashMap<>();

    private Gifs() {}

    static synchronized Sheet convert(File file, int maxBytes) throws IOException {
        String key = file.getAbsolutePath();
        long size = file.length();
        long modified = file.lastModified();
        Cached cached = CACHE.get(key);
        if (cached != null && cached.size() == size && cached.modified() == modified && cached.maxBytes() == maxBytes) {
            return cached.sheet();
        }
        Sheet sheet = read(file, maxBytes);
        CACHE.put(key, new Cached(size, modified, maxBytes, sheet));
        return sheet;
    }

    private static Sheet read(File file, int maxBytes) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(file)) {
            var readers = ImageIO.getImageReadersByFormatName("gif");
            if (input == null || !readers.hasNext()) throw new IOException("no se puede leer el GIF");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, false, false);
                return convert(reader, maxBytes);
            } finally {
                reader.dispose();
            }
        }
    }

    private static Sheet convert(ImageReader reader, int maxBytes) throws IOException {
        int count = reader.getNumImages(true);
        if (count < 1 || count > MAX_SOURCE_FRAMES) throw new IOException("tiene demasiados cuadros");
        Node screen = child(reader.getStreamMetadata().getAsTree("javax_imageio_gif_stream_1.0"),
                "LogicalScreenDescriptor");
        int width = screen == null ? reader.getWidth(0) : number(screen, "logicalScreenWidth");
        int height = screen == null ? reader.getHeight(0) : number(screen, "logicalScreenHeight");
        if (width < 1 || height < 1 || width > MAX_SIDE || height > MAX_SIDE) {
            throw new IOException("supera " + MAX_SIDE + " px");
        }

        // Si hay más cuadros que el máximo se toman repartidos; la duración total no cambia.
        int frames = Math.min(count, MAX_FRAMES);
        List<BufferedImage> kept = new ArrayList<>();
        BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        long total = 0;
        for (int i = 0; i < count; i++) {
            BufferedImage frame = reader.read(i);
            Node root = reader.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0");
            Node descriptor = child(root, "ImageDescriptor");
            Node control = child(root, "GraphicControlExtension");
            int left = descriptor == null ? 0 : number(descriptor, "imageLeftPosition");
            int top = descriptor == null ? 0 : number(descriptor, "imageTopPosition");
            int delay = control == null ? 10 : number(control, "delayTime");
            String disposal = control == null ? "" : control.getAttributes().getNamedItem("disposalMethod").getNodeValue();
            // Igual que los navegadores: una demora de 0 o 1 centésimas se toma como 100 ms.
            total += (delay < 2 ? 10 : delay) * 10L;

            BufferedImage before = disposal.equals("restoreToPrevious") ? copy(canvas) : null;
            Graphics2D g = canvas.createGraphics();
            g.drawImage(frame, left, top, null);
            g.dispose();
            if (kept.size() < frames && i == (int) ((long) kept.size() * count / frames)) kept.add(copy(canvas));
            if (before != null) {
                canvas = before;
            } else if (disposal.equals("restoreToBackgroundColor")) {
                Graphics2D clear = canvas.createGraphics();
                clear.setComposite(AlphaComposite.Clear);
                clear.fillRect(left, top, frame.getWidth(), frame.getHeight());
                clear.dispose();
            }
        }

        // Se reduce hasta que la cuadrícula quepa en 2048 px y en el límite de tamaño.
        double scale = Math.min(1.0, Math.min(640.0 / width, 360.0 / height));
        while (true) {
            int w = Math.max(1, (int) (width * scale));
            int h = Math.max(1, (int) (height * scale));
            int columns = Math.max(1, Math.min(kept.size(), (int) Math.ceil(Math.sqrt(kept.size() * (double) h / w))));
            int rows = (kept.size() + columns - 1) / columns;
            if (w * columns <= MAX_SIDE && h * rows <= MAX_SIDE) {
                BufferedImage sheet = new BufferedImage(w * columns, h * rows, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = sheet.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                for (int i = 0; i < kept.size(); i++) {
                    g.drawImage(kept.get(i), (i % columns) * w, (i / columns) * h, w, h, null);
                }
                g.dispose();
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                ImageIO.write(sheet, "png", out);
                if (out.size() <= maxBytes) {
                    return new Sheet(out.toByteArray(), kept.size(), columns,
                            (int) Math.max(20, total / kept.size()));
                }
            }
            if (w <= 16 || h <= 16) throw new IOException("no se puede reducir lo suficiente");
            scale *= 0.85;
        }
    }

    private static BufferedImage copy(BufferedImage image) {
        BufferedImage result = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = result.createGraphics();
        g.drawImage(image, 0, 0, null);
        g.dispose();
        return result;
    }

    private static Node child(Node root, String name) {
        for (Node node = root.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node.getNodeName().equals(name)) return node;
        }
        return null;
    }

    private static int number(Node node, String attribute) {
        return Integer.parseInt(node.getAttributes().getNamedItem(attribute).getNodeValue());
    }
}
