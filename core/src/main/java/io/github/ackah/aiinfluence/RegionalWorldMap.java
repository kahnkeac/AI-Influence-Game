package io.github.ackah.aiinfluence;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Vector2;
import java.util.*;

public class RegionalWorldMap {
    private Texture worldMapTexture;
    private Pixmap worldMapPixmap;
    private Texture overlayTexture;
    private Pixmap overlayPixmap;
    private List<Region> regions;
    private int[][] regionMap;
    private Region hoveredRegion;
    private Region selectedRegion;
    private int mapWidth, mapHeight;
    
    // Zoom and pan
    private float zoom = 1.0f;
    private float minZoom = 0.5f;
    private float maxZoom = 4.0f;
    private Vector2 panOffset = new Vector2(0, 0);
    
    public static class Region {
        public int id;
        public String name;
        public Color color;
        public float influence = 0;
        public float population;
        public Set<Integer> pixelIndices;
        public int centerX, centerY;
        public int minX, minY, maxX, maxY;
        public int pixelCount;
        private int mapWidth;
        
        public Region(int id, Color color) {
            this.id = id;
            this.color = color;
            this.pixelIndices = new HashSet<>();
            this.minX = Integer.MAX_VALUE;
            this.minY = Integer.MAX_VALUE;
            this.maxX = Integer.MIN_VALUE;
            this.maxY = Integer.MIN_VALUE;
            this.pixelCount = 0;
            this.name = "Unknown Region"; // Default name
            this.population = 10f; // Default population
        }
        
        public void addPixel(int x, int y, int width) {
            pixelIndices.add(y * width + x);
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
            pixelCount++;
        }
        
        public void calculateCenter() {
            if (pixelCount > 0) {
                long sumX = 0, sumY = 0;
                for (int pixel : pixelIndices) {
                    sumX += pixel % mapWidth;
                    sumY += pixel / mapWidth;
                }
                centerX = (int)(sumX / pixelCount);
                centerY = (int)(sumY / pixelCount);
            }
        }
        
        public void setMapWidth(int width) { 
            this.mapWidth = width; 
        }
    }
    
    public RegionalWorldMap() {
        loadMap();
        detectRegionsWithFloodFill();
        identifyRegionsByPosition();
        createOverlay();
    }
    
    private void loadMap() {
        worldMapTexture = new Texture(Gdx.files.internal("world_map.png"));
        worldMapTexture.getTextureData().prepare();
        worldMapPixmap = worldMapTexture.getTextureData().consumePixmap();
        mapWidth = worldMapPixmap.getWidth();
        mapHeight = worldMapPixmap.getHeight();
        regionMap = new int[mapWidth][mapHeight];
        System.out.println("Map dimensions: " + mapWidth + "x" + mapHeight);
    }
    
    private void detectRegionsWithFloodFill() {
        regions = new ArrayList<>();
        boolean[][] visited = new boolean[mapWidth][mapHeight];
        int regionId = 0;
        
        // Initialize regionMap
        for (int x = 0; x < mapWidth; x++) {
            for (int y = 0; y < mapHeight; y++) {
                regionMap[x][y] = -1;
            }
        }
        
        // Scan and flood-fill each region
        for (int y = 0; y < mapHeight; y++) {
            for (int x = 0; x < mapWidth; x++) {
                if (!visited[x][y]) {
                    Color pixelColor = new Color();
                    int pixel = worldMapPixmap.getPixel(x, y);
                    Color.rgba8888ToColor(pixelColor, pixel);
                    
                    // Skip ocean and water bodies
                    if (isWater(pixelColor)) {
                        visited[x][y] = true;
                        continue;
                    }
                    
                    // Skip white/very light colors
                    if (pixelColor.r > 0.95f && pixelColor.g > 0.95f && pixelColor.b > 0.95f) {
                        visited[x][y] = true;
                        continue;
                    }
                    
                    // Skip black borders
                    if (pixelColor.r < 0.1f && pixelColor.g < 0.1f && pixelColor.b < 0.1f) {
                        visited[x][y] = true;
                        continue;
                    }
                    
                    Region newRegion = new Region(regionId, pixelColor);
                    newRegion.setMapWidth(mapWidth);
                    floodFill(x, y, pixel, newRegion, visited, regionId);
                    
                    // Only add regions larger than noise threshold
                    if (newRegion.pixelCount > 500) {
                        newRegion.calculateCenter();
                        regions.add(newRegion);
                        regionId++;
                    }
                }
            }
        }
        
        System.out.println("Detected " + regions.size() + " regions");
    }
    
    private void floodFill(int startX, int startY, int targetColor, Region region, 
                          boolean[][] visited, int regionId) {
        Queue<Point> queue = new LinkedList<>();
        queue.add(new Point(startX, startY));
        
        while (!queue.isEmpty()) {
            Point p = queue.poll();
            int x = p.x;
            int y = p.y;
            
            if (x < 0 || x >= mapWidth || y < 0 || y >= mapHeight) continue;
            if (visited[x][y]) continue;
            
            int pixel = worldMapPixmap.getPixel(x, y);
            Color pixelColor = new Color();
            Color.rgba8888ToColor(pixelColor, pixel);
            
            // Stop at water/ocean
            if (isWater(pixelColor)) {
                visited[x][y] = true;
                continue;
            }
            
            // Stop at white
            if (pixelColor.r > 0.95f && pixelColor.g > 0.95f && pixelColor.b > 0.95f) {
                visited[x][y] = true;
                continue;
            }
            
            // Use tight color matching
            if (!colorsMatch(pixel, targetColor, 15)) continue;
            
            visited[x][y] = true;
            region.addPixel(x, y, mapWidth);
            regionMap[x][y] = regionId;
            
            // Add all 8 neighbors
            queue.add(new Point(x + 1, y));
            queue.add(new Point(x - 1, y));
            queue.add(new Point(x, y + 1));
            queue.add(new Point(x, y - 1));
            queue.add(new Point(x + 1, y + 1));
            queue.add(new Point(x + 1, y - 1));
            queue.add(new Point(x - 1, y + 1));
            queue.add(new Point(x - 1, y - 1));
        }
    }
    
    private boolean colorsMatch(int pixel1, int pixel2, int tolerance) {
        Color c1 = new Color();
        Color c2 = new Color();
        Color.rgba8888ToColor(c1, pixel1);
        Color.rgba8888ToColor(c2, pixel2);
        
        float dr = Math.abs(c1.r - c2.r) * 255;
        float dg = Math.abs(c1.g - c2.g) * 255;
        float db = Math.abs(c1.b - c2.b) * 255;
        
        return dr < tolerance && dg < tolerance && db < tolerance;
    }
    
    private boolean isWater(Color color) {
        // Ocean blue - main background (purple-blue in this map)
        if (color.r > 0.3f && color.r < 0.6f && 
            color.g < 0.5f && 
            color.b > 0.6f && color.b < 0.9f) return true;
        
        // Darker blue
        if (color.r < 0.3f && color.g < 0.3f && color.b > 0.4f) return true;
        
        // Light blue
        if (color.r < 0.4f && color.g < 0.5f && color.b > 0.6f) return true;
        
        return false;
    }
    
    private void identifyRegionsByPosition() {
        // Create a mapping table based on the coordinates you provided
        Map<String, RegionData> regionDataMap = new HashMap<>();
        
        // North America
        regionDataMap.put("0.17,0.43", new RegionData("United States", 331f));
        regionDataMap.put("0.10,0.20", new RegionData("Alaska", 0.7f));
        regionDataMap.put("0.09,0.20", new RegionData("Alaska", 0.7f)); // Alternative coordinate
        regionDataMap.put("0.18,0.30", new RegionData("Canada", 38f));
        regionDataMap.put("0.20,0.30", new RegionData("Canada", 38f)); // Alternative
        regionDataMap.put("0.17,0.54", new RegionData("Mexico", 128f));
        regionDataMap.put("0.17,0.52", new RegionData("Mexico", 128f)); // Alternative
        regionDataMap.put("0.24,0.54", new RegionData("Cuba", 11f));
        regionDataMap.put("0.22,0.58", new RegionData("Central America", 50f));
        regionDataMap.put("0.28,0.19", new RegionData("Arctic Islands", 0.1f));
        regionDataMap.put("0.29,0.22", new RegionData("Arctic Islands", 0.1f)); // Alternative
        
        // South America
        regionDataMap.put("0.25,0.63", new RegionData("Venezuela", 28f));
        regionDataMap.put("0.26,0.64", new RegionData("Venezuela", 28f)); // Alternative
        regionDataMap.put("0.31,0.69", new RegionData("Brazil", 212f));
        regionDataMap.put("0.31,0.70", new RegionData("Brazil", 212f)); // Alternative
        regionDataMap.put("0.28,0.81", new RegionData("Argentina", 45f));
        
        // Europe
        regionDataMap.put("0.42,0.28", new RegionData("Iceland", 0.4f));
        regionDataMap.put("0.50,0.29", new RegionData("Scandinavia", 30f));
        regionDataMap.put("0.50,0.39", new RegionData("Central Europe", 180f));
        regionDataMap.put("0.50,0.40", new RegionData("Central Europe", 180f)); // Alternative
        
        // Africa
        regionDataMap.put("0.52,0.56", new RegionData("Northern Africa", 250f));
        regionDataMap.put("0.53,0.57", new RegionData("Northern Africa", 250f)); // Alternative
        regionDataMap.put("0.44,0.54", new RegionData("Western Africa", 400f));
        regionDataMap.put("0.45,0.54", new RegionData("Western Africa", 400f)); // Alternative
        regionDataMap.put("0.53,0.68", new RegionData("Central Africa", 180f));
        regionDataMap.put("0.53,0.67", new RegionData("Central Africa", 180f)); // Alternative
        regionDataMap.put("0.52,0.77", new RegionData("Southern Africa", 70f));
        regionDataMap.put("0.53,0.76", new RegionData("Southern Africa", 70f)); // Alternative
        regionDataMap.put("0.59,0.74", new RegionData("Madagascar", 28f));
        
        // Asia
        regionDataMap.put("0.71,0.27", new RegionData("Russia", 146f));
        regionDataMap.put("0.71,0.26", new RegionData("Russia", 146f)); // Alternative
        regionDataMap.put("0.65,0.38", new RegionData("Kazakhstan", 19f));
        regionDataMap.put("0.64,0.39", new RegionData("Kazakhstan", 19f)); // Alternative
        regionDataMap.put("0.74,0.39", new RegionData("Mongolia", 3f));
        regionDataMap.put("0.75,0.46", new RegionData("China", 1439f));
        regionDataMap.put("0.75,0.45", new RegionData("China", 1439f)); // Alternative
        regionDataMap.put("0.81,0.44", new RegionData("Korea", 78f));
        regionDataMap.put("0.81,0.43", new RegionData("Korea", 78f)); // Alternative
        regionDataMap.put("0.85,0.44", new RegionData("Japan", 126f));
        regionDataMap.put("0.84,0.45", new RegionData("Japan", 126f)); // Alternative
        regionDataMap.put("0.60,0.48", new RegionData("Middle East", 400f));
        regionDataMap.put("0.61,0.49", new RegionData("Middle East", 400f)); // Alternative
        regionDataMap.put("0.69,0.53", new RegionData("India", 1380f));
        regionDataMap.put("0.70,0.53", new RegionData("India", 1380f)); // Alternative
        regionDataMap.put("0.76,0.56", new RegionData("Indochina", 250f));
        regionDataMap.put("0.76,0.57", new RegionData("Indochina", 250f)); // Alternative
        regionDataMap.put("0.79,0.64", new RegionData("Oceanic Islands", 700f));
        regionDataMap.put("0.87,0.67", new RegionData("Oceanic Islands", 700f)); // Alternative small islands
        
        // Oceania
        regionDataMap.put("0.85,0.77", new RegionData("Australia", 26f));
        regionDataMap.put("0.84,0.78", new RegionData("Australia", 26f)); // Alternative
        regionDataMap.put("0.93,0.91", new RegionData("New Zealand", 5f));
        regionDataMap.put("0.93,0.90", new RegionData("New Zealand", 5f)); // Alternative
        
        // Other
        regionDataMap.put("0.38,0.18", new RegionData("Greenland", 0.06f));
        regionDataMap.put("0.38,0.17", new RegionData("Greenland", 0.06f)); // Alternative
        
        // Identify regions
        for (Region region : regions) {
            float nx = (float)region.centerX / mapWidth;
            float ny = (float)region.centerY / mapHeight;
            
            // Try exact match first
            String key = String.format("%.2f,%.2f", nx, ny);
            RegionData data = regionDataMap.get(key);
            
            if (data != null) {
                region.name = data.name;
                region.population = data.population;
                System.out.println("Region at " + key + " identified as: " + region.name);
            } else {
                // Find closest match
                String closestKey = null;
                float minDist = 0.05f; // Maximum distance threshold
                
                for (String mapKey : regionDataMap.keySet()) {
                    String[] parts = mapKey.split(",");
                    float mx = Float.parseFloat(parts[0]);
                    float my = Float.parseFloat(parts[1]);
                    
                    float dist = (float)Math.sqrt((nx - mx) * (nx - mx) + (ny - my) * (ny - my));
                    if (dist < minDist) {
                        minDist = dist;
                        closestKey = mapKey;
                    }
                }
                
                if (closestKey != null) {
                    data = regionDataMap.get(closestKey);
                    region.name = data.name;
                    region.population = data.population;
                    System.out.println("Region at " + key + " matched to " + closestKey + " as: " + region.name);
                } else {
                    region.name = "Unknown Region";
                    region.population = 10f;
                    System.out.println("Region at " + key + " could not be identified");
                }
            }
        }
    }
    
    private static class RegionData {
        String name;
        float population;
        
        RegionData(String name, float population) {
            this.name = name;
            this.population = population;
        }
    }
    
    private void createOverlay() {
        overlayPixmap = new Pixmap(mapWidth, mapHeight, Pixmap.Format.RGBA8888);
        overlayPixmap.setColor(0, 0, 0, 0);
        overlayPixmap.fill();
        overlayTexture = new Texture(overlayPixmap);
    }
    
    public void updateOverlay() {
        overlayPixmap.setColor(0, 0, 0, 0);
        overlayPixmap.fill();
        
        // Draw influence
        for (Region region : regions) {
            if (region.influence > 0) {
                float alpha = region.influence / 100f * 0.5f;
                overlayPixmap.setColor(1f, 0.1f, 0.1f, alpha);
                
                for (int pixelIndex : region.pixelIndices) {
                    int x = pixelIndex % mapWidth;
                    int y = pixelIndex / mapWidth;
                    overlayPixmap.drawPixel(x, y);
                }
            }
        }
        
        // Highlight hovered region
        if (hoveredRegion != null) {
            overlayPixmap.setColor(1f, 1f, 0.3f, 0.3f);
            for (int pixelIndex : hoveredRegion.pixelIndices) {
                int x = pixelIndex % mapWidth;
                int y = pixelIndex / mapWidth;
                overlayPixmap.drawPixel(x, y);
            }
        }
        
        // Highlight selected region
        if (selectedRegion != null) {
            overlayPixmap.setColor(0.3f, 1f, 1f, 0.4f);
            for (int pixelIndex : selectedRegion.pixelIndices) {
                int x = pixelIndex % mapWidth;
                int y = pixelIndex / mapWidth;
                overlayPixmap.drawPixel(x, y);
            }
        }
        
        overlayTexture.dispose();
        overlayTexture = new Texture(overlayPixmap);
    }
    
    public Region getRegionAt(float screenX, float screenY) {
        float mapX = (screenX - panOffset.x) / zoom;
        float mapY = (screenY - panOffset.y) / zoom;
        
        int px = (int)(mapX * mapWidth / 800f);
        int py = (int)((480 - mapY) * mapHeight / 480f);
        
        if (px >= 0 && px < mapWidth && py >= 0 && py < mapHeight) {
            // Check if it's water first
            Color pixelColor = new Color();
            int pixel = worldMapPixmap.getPixel(px, py);
            Color.rgba8888ToColor(pixelColor, pixel);
            
            if (isWater(pixelColor)) {
                return null; // Don't select water
            }
            
            int regionId = regionMap[px][py];
            if (regionId >= 0 && regionId < regions.size()) {
                return regions.get(regionId);
            }
        }
        
        return null;
    }
    
    public int getMapWidth() { return mapWidth; }
    public int getMapHeight() { return mapHeight; }
    
    // Zoom methods
    public void zoomIn() {
        zoom = Math.min(zoom * 1.1f, maxZoom);
    }
    
    public void zoomOut() {
        zoom = Math.max(zoom * 0.9f, minZoom);
    }
    
    public void setZoom(float newZoom) {
        zoom = Math.max(minZoom, Math.min(maxZoom, newZoom));
    }
    
    public float getZoom() {
        return zoom;
    }
    
    public void pan(float dx, float dy) {
        panOffset.x += dx;
        panOffset.y += dy;
        
        float maxPanX = Math.max(0, (800 * zoom - 800) / 2);
        float maxPanY = Math.max(0, (480 * zoom - 480) / 2);
        panOffset.x = Math.max(-maxPanX, Math.min(maxPanX, panOffset.x));
        panOffset.y = Math.max(-maxPanY, Math.min(maxPanY, panOffset.y));
    }
    
    public Vector2 getPanOffset() {
        return panOffset;
    }
    
    public void draw(SpriteBatch batch) {
        batch.draw(worldMapTexture, panOffset.x, panOffset.y, 800 * zoom, 480 * zoom);
        batch.draw(overlayTexture, panOffset.x, panOffset.y, 800 * zoom, 480 * zoom);
    }
    
    public void setHoveredRegion(Region region) {
        hoveredRegion = region;
    }
    
    public void setSelectedRegion(Region region) {
        selectedRegion = region;
    }
    
    public Region getHoveredRegion() {
        return hoveredRegion;
    }
    
    public Region getSelectedRegion() {
        return selectedRegion;
    }
    
    public List<Region> getAllRegions() {
        return regions;
    }
    
    public void dispose() {
        worldMapTexture.dispose();
        overlayTexture.dispose();
        worldMapPixmap.dispose();
        overlayPixmap.dispose();
    }
    
    private static class Point {
        int x, y;
        Point(int x, int y) {
            this.x = x;
            this.y = y;
        }
    }
}
