package io.github.ackah.aiinfluence.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.ScreenUtils;
import io.github.ackah.aiinfluence.*;

public class RegionalGameScreen implements Screen, InputProcessor {
    private final AIInfluenceGame game;
    private OrthographicCamera camera;
    private SpriteBatch batch;
    private RegionalWorldMap worldMap;
    
    private boolean isDragging = false;
    private Vector2 lastTouch = new Vector2();
    private boolean isPinching = false;
    private float initialDistance = 0;
    private float initialZoom = 1;
    
    private float globalInfluence = 0;
    
    // Debug coordinates
    private float debugX = 0;
    private float debugY = 0;
    
    public RegionalGameScreen(AIInfluenceGame game) {
        this.game = game;
        camera = new OrthographicCamera();
        camera.setToOrtho(false, 800, 480);
        batch = new SpriteBatch();
        worldMap = new RegionalWorldMap();
        Gdx.input.setInputProcessor(this);
    }
    
    @Override
    public void render(float delta) {
        handleInput();
        updateGame(delta);
        
        ScreenUtils.clear(0.1f, 0.1f, 0.1f, 1);
        
        camera.update();
        batch.setProjectionMatrix(camera.combined);
        
        worldMap.updateOverlay();
        batch.begin();
        worldMap.draw(batch);
        batch.end();
        
        drawUI();
    }
    
    private void handleInput() {
        Vector3 mousePos = new Vector3(Gdx.input.getX(), Gdx.input.getY(), 0);
        camera.unproject(mousePos);
        
        // Calculate normalized debug coordinates (0-1 range)
        // Account for zoom and pan
        float zoom = worldMap.getZoom();
        Vector2 pan = worldMap.getPanOffset();
        float mapX = (mousePos.x - pan.x) / zoom;
        float mapY = (mousePos.y - pan.y) / zoom;
        
        // Normalize to 0-1 range based on map dimensions
        debugX = mapX / 800f;
        debugY = 1.0f - (mapY / 480f);  // Flip Y to match the debug output format
        
        RegionalWorldMap.Region region = worldMap.getRegionAt(mousePos.x, mousePos.y);
        worldMap.setHoveredRegion(region);
        
        if (Gdx.input.isKeyJustPressed(Input.Keys.SPACE)) {
            RegionalWorldMap.Region selected = worldMap.getSelectedRegion();
            if (selected != null) {
                selected.influence = Math.min(100, selected.influence + 15);
            }
        }
        
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            game.setScreen(new MainMenuScreen(game));
            dispose();
        }
        
        if (Gdx.input.isKeyPressed(Input.Keys.PLUS) || Gdx.input.isKeyPressed(Input.Keys.EQUALS)) {
            worldMap.zoomIn();
        }
        if (Gdx.input.isKeyPressed(Input.Keys.MINUS)) {
            worldMap.zoomOut();
        }
    }
    
    private void updateGame(float delta) {
        float totalInfluence = 0;
        float totalPopulation = 0;
        
        for (RegionalWorldMap.Region region : worldMap.getAllRegions()) {
            totalInfluence += region.influence * region.population;
            totalPopulation += region.population;
        }
        
        if (totalPopulation > 0) {
            globalInfluence = totalInfluence / totalPopulation;
        }
    }
    
    private void drawUI() {
        game.batch.begin();
        
        game.font.setColor(Color.WHITE);
        game.font.draw(game.batch, "AI INFLUENCE - Regional Control", 10, 470);
        game.font.draw(game.batch, "Global Influence: " + (int)globalInfluence + "%", 10, 450);
        game.font.draw(game.batch, "Regions: " + worldMap.getAllRegions().size(), 10, 430);
        
        // DEBUG COORDINATES - BRIGHT RED FOR VISIBILITY
        game.font.setColor(Color.RED);
        game.font.draw(game.batch, "DEBUG POS: (" + String.format("%.2f", debugX) + ", " + 
                       String.format("%.2f", debugY) + ")", 10, 410);
        
        // Show region center if hovering
        RegionalWorldMap.Region hovered = worldMap.getHoveredRegion();
        if (hovered != null) {
            game.font.setColor(Color.YELLOW);
            game.font.draw(game.batch, "Region: " + hovered.name, 10, 100);
            game.font.draw(game.batch, "Population: " + (int)hovered.population + "M", 10, 80);
            game.font.draw(game.batch, "Influence: " + (int)hovered.influence + "%", 10, 60);
            
            // Show the region's center coordinates for comparison
            float regionCenterX = (float)hovered.centerX / 1920f;  // Assuming map width
            float regionCenterY = (float)hovered.centerY / 1080f;  // Assuming map height
            game.font.setColor(Color.ORANGE);
            game.font.draw(game.batch, "Region Center: (" + String.format("%.2f", regionCenterX) + 
                          ", " + String.format("%.2f", regionCenterY) + ")", 10, 40);
        }
        
        RegionalWorldMap.Region selected = worldMap.getSelectedRegion();
        if (selected != null) {
            game.font.setColor(Color.CYAN);
            game.font.draw(game.batch, "Selected: " + selected.name, 10, 140);
        }
        
        game.font.setColor(Color.GRAY);
        game.font.draw(game.batch, "Scroll: Zoom | Click: Select | Space: Influence", 10, 20);
        game.font.draw(game.batch, "Zoom: " + (int)(worldMap.getZoom() * 100) + "%", 700, 20);
        
        // Instructions for debugging
        game.font.setColor(Color.MAGENTA);
        game.font.draw(game.batch, "HOVER OVER REGIONS TO SEE COORDINATES", 250, 390);
        
        game.batch.end();
    }
    
    @Override
    public boolean scrolled(float amountX, float amountY) {
        if (amountY < 0) {
            worldMap.zoomIn();
        } else {
            worldMap.zoomOut();
        }
        return true;
    }
    
    @Override
    public boolean touchDown(int screenX, int screenY, int pointer, int button) {
        Vector3 worldPos = new Vector3(screenX, screenY, 0);
        camera.unproject(worldPos);
        
        if (pointer == 0) {
            RegionalWorldMap.Region region = worldMap.getRegionAt(worldPos.x, worldPos.y);
            if (region != null) {
                worldMap.setSelectedRegion(region);
                
                // Print to console when clicked
                float regionCenterX = (float)region.centerX / 1920f;
                float regionCenterY = (float)region.centerY / 1080f;
                System.out.println("CLICKED: " + region.name + " at (" + 
                                 String.format("%.2f", regionCenterX) + ", " + 
                                 String.format("%.2f", regionCenterY) + ")");
            }
            isDragging = true;
            lastTouch.set(screenX, screenY);
        } else if (pointer == 1) {
            isPinching = true;
            initialDistance = new Vector2(Gdx.input.getX(0), Gdx.input.getY(0))
                .dst(new Vector2(Gdx.input.getX(1), Gdx.input.getY(1)));
            initialZoom = worldMap.getZoom();
        }
        return true;
    }
    
    @Override
    public boolean touchDragged(int screenX, int screenY, int pointer) {
        if (isPinching && pointer <= 1) {
            float distance = new Vector2(Gdx.input.getX(0), Gdx.input.getY(0))
                .dst(new Vector2(Gdx.input.getX(1), Gdx.input.getY(1)));
            worldMap.setZoom(initialZoom * (distance / initialDistance));
        } else if (isDragging && !isPinching && pointer == 0) {
            float dx = screenX - lastTouch.x;
            float dy = -(screenY - lastTouch.y);
            worldMap.pan(dx, dy);
            lastTouch.set(screenX, screenY);
        }
        return true;
    }
    
    @Override
    public boolean touchUp(int screenX, int screenY, int pointer, int button) {
        if (pointer == 0) isDragging = false;
        else if (pointer == 1) isPinching = false;
        return true;
    }
    
    @Override
    public boolean touchCancelled(int screenX, int screenY, int pointer, int button) {
        return touchUp(screenX, screenY, pointer, button);
    }
    
    @Override
    public boolean keyDown(int keycode) { return false; }
    @Override
    public boolean keyUp(int keycode) { return false; }
    @Override
    public boolean keyTyped(char character) { return false; }
    @Override
    public boolean mouseMoved(int screenX, int screenY) { return false; }
    
    @Override
    public void show() {}
    @Override
    public void resize(int width, int height) {}
    @Override
    public void pause() {}
    @Override
    public void resume() {}
    @Override
    public void hide() {}
    @Override
    public void dispose() {
        batch.dispose();
        worldMap.dispose();
        Gdx.input.setInputProcessor(null);
    }
}
