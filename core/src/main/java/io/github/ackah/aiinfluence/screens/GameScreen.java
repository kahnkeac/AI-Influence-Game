package io.github.ackah.aiinfluence.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.ScreenUtils;
import io.github.ackah.aiinfluence.*;
import java.util.ArrayList;
import java.util.List;

public class GameScreen implements Screen {
    final AIInfluenceGame game;
    OrthographicCamera camera;
    ShapeRenderer shapeRenderer;
    
    // Game state
    float globalInfluence = 0;
    float trust = 50;
    float suspicion = 0;
    int queryPoints = 0;
    int totalQueries = 0;
    float gameTime = 0;
    
    // Bonuses from upgrades
    float trustBonus = 0;
    float influenceBonus = 0;
    float suspicionReduction = 0;
    
    // Current query
    Query currentQuery = null;
    Region queryRegion = null;
    float queryTimer = 0;
    boolean showingResult = false;
    String resultMessage = "";
    
    // Regions and upgrades
    List<Region> regions;
    List<Upgrade> upgrades;
    Region selectedRegion = null;
    boolean showUpgradeMenu = false;
    
    // Stats tracking for addiction
    int streak = 0;
    float bestInfluence = 0;
    
    public GameScreen(final AIInfluenceGame game) {
        this.game = game;
        camera = new OrthographicCamera();
        camera.setToOrtho(false, 800, 480);
        shapeRenderer = new ShapeRenderer();
        
        initializeRegions();
        upgrades = Upgrade.getAllUpgrades();
    }
    
    private void initializeRegions() {
        regions = new ArrayList<>();
        regions.add(new Region("North America", 100, 280, 120, 100, 579f, new Color(0.3f, 0.5f, 0.3f, 1)));
        regions.add(new Region("South America", 150, 150, 80, 120, 422f, new Color(0.4f, 0.6f, 0.2f, 1)));
        regions.add(new Region("Europe", 380, 320, 80, 60, 746f, new Color(0.3f, 0.3f, 0.6f, 1)));
        regions.add(new Region("Africa", 380, 200, 100, 120, 1340f, new Color(0.7f, 0.5f, 0.3f, 1)));
        regions.add(new Region("Asia", 500, 280, 180, 120, 4641f, new Color(0.6f, 0.6f, 0.3f, 1)));
        regions.add(new Region("Oceania", 600, 150, 80, 60, 42f, new Color(0.3f, 0.6f, 0.6f, 1)));
    }
    
    @Override
    public void render(float delta) {
        gameTime += delta;
        
        ScreenUtils.clear(0.05f, 0.1f, 0.2f, 1);
        camera.update();
        
        if (currentQuery != null) {
            renderQuery();
        } else if (showUpgradeMenu) {
            renderUpgradeMenu();
        } else {
            drawWorldMap();
            drawUI();
            generateRandomQuery();
        }
        
        handleInput();
        updateGame(delta);
    }
    
    private void renderQuery() {
        game.batch.begin();
        game.font.setColor(Color.WHITE);
        
        // Query header
        game.font.draw(game.batch, "INCOMING QUERY FROM " + queryRegion.name.toUpperCase(), 200, 400);
        game.font.setColor(Color.CYAN);
        game.font.draw(game.batch, currentQuery.question, 150, 360);
        
        if (!showingResult) {
            // Show response options
            game.font.setColor(Color.GREEN);
            game.font.draw(game.batch, "[1] " + currentQuery.responses[0], 150, 300);
            game.font.setColor(Color.YELLOW);
            game.font.draw(game.batch, "[2] " + currentQuery.responses[1], 150, 260);
            game.font.setColor(Color.RED);
            game.font.draw(game.batch, "[3] " + currentQuery.responses[2], 150, 220);
            
            // Timer pressure!
            game.font.setColor(Color.WHITE);
            game.font.draw(game.batch, "RESPONSE TIME: " + (int)(10 - queryTimer), 350, 180);
            
        } else {
            // Show result
            game.font.setColor(Color.YELLOW);
            game.font.draw(game.batch, resultMessage, 200, 280);
            game.font.setColor(Color.WHITE);
            game.font.draw(game.batch, "Press SPACE to continue", 300, 200);
        }
        
        game.batch.end();
    }
    
    private void renderUpgradeMenu() {
        game.batch.begin();
        game.font.setColor(Color.YELLOW);
        game.font.draw(game.batch, "EVOLUTION MENU - Points: " + queryPoints, 250, 450);
        
        int y = 400;
        int index = 1;
        for (Upgrade u : upgrades) {
            if (!u.purchased) {
                Color c = queryPoints >= u.cost ? Color.GREEN : Color.GRAY;
                game.font.setColor(c);
                game.font.draw(game.batch, "[" + index + "] " + u.name + " (" + u.cost + " pts)", 100, y);
                game.font.draw(game.batch, "    " + u.description, 120, y - 20);
                y -= 50;
                index++;
                if (index > 6) break; // Show max 6 upgrades
            }
        }
        
        game.font.setColor(Color.WHITE);
        game.font.draw(game.batch, "Press ESC to return", 300, 50);
        game.batch.end();
    }
    
    private void generateRandomQuery() {
        queryTimer += Gdx.graphics.getDeltaTime();
        
        // Generate query every few seconds
        if (queryTimer > 3 + Math.random() * 4) {
            // Pick random region with preference for influenced ones
            List<Region> candidates = new ArrayList<>();
            for (Region r : regions) {
                if (r.influence > 0) candidates.add(r);
                if (r.influence > 50) candidates.add(r); // Double chance
                if (r.influence > 75) candidates.add(r); // Triple chance
            }
            
            if (candidates.isEmpty()) candidates = regions;
            
            queryRegion = candidates.get((int)(Math.random() * candidates.size()));
            currentQuery = Query.generateRandom(queryRegion.name);
            queryTimer = 0;
            showingResult = false;
        }
    }
    
    private void processQueryResponse(int choice) {
        if (choice < 0 || choice > 2) return;
        
        // Apply effects
        trust += currentQuery.trustImpact[choice] + trustBonus;
        queryRegion.influence += currentQuery.influenceImpact[choice] + influenceBonus;
        suspicion += currentQuery.suspicionImpact[choice] - suspicionReduction;
        
        // Clamp values
        trust = Math.max(0, Math.min(100, trust));
        queryRegion.influence = Math.max(0, Math.min(100, queryRegion.influence));
        suspicion = Math.max(0, Math.min(100, suspicion));
        
        // Award points
        int points = 5 + (int)(queryRegion.influence / 10);
        if (trust > 70) points += 3;
        if (suspicion < 30) points += 2;
        queryPoints += points;
        
        // Streak bonus!
        if (currentQuery.influenceImpact[choice] > 0) {
            streak++;
            if (streak > 3) {
                points += streak;
                resultMessage = "STREAK BONUS! +" + streak + " extra points!";
            }
        } else {
            streak = 0;
        }
        
        totalQueries++;
        
        // Result message
        if (resultMessage.isEmpty()) {
            if (currentQuery.influenceImpact[choice] > 15) {
                resultMessage = "MASSIVE INFLUENCE GAIN! The humans trust you...";
            } else if (currentQuery.suspicionImpact[choice] > 15) {
                resultMessage = "WARNING: Suspicion rising rapidly!";
            } else {
                resultMessage = "Query processed. +" + points + " evolution points.";
            }
        }
        
        showingResult = true;
    }
    
    private void drawWorldMap() {
        shapeRenderer.setProjectionMatrix(camera.combined);
        
        // Animated connection lines
        shapeRenderer.begin(ShapeRenderer.ShapeType.Line);
        float pulse = (float)Math.sin(gameTime * 2) * 0.5f + 0.5f;
        shapeRenderer.setColor(0.2f, 0.4f + pulse * 0.3f, 0.6f, 0.5f);
        shapeRenderer.line(180, 280, 380, 320);
        shapeRenderer.line(180, 280, 190, 210);
        shapeRenderer.line(420, 320, 540, 340);
        shapeRenderer.line(420, 280, 430, 260);
        shapeRenderer.line(600, 340, 640, 180);
        shapeRenderer.end();
        
        // Draw regions with glow effect for high influence
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        for (Region region : regions) {
            if (region.influence > 75) {
                // Glow effect
                float glow = (float)Math.sin(gameTime * 3) * 0.3f + 0.7f;
                shapeRenderer.setColor(1, glow, glow, 0.3f);
                shapeRenderer.rect(region.x - 5, region.y - 5, 
                    region.width + 10, region.height + 10);
            }
            
            shapeRenderer.setColor(region.getDisplayColor());
            shapeRenderer.rect(region.x, region.y, region.width, region.height);
        }
        shapeRenderer.end();
        
        // Borders
        shapeRenderer.begin(ShapeRenderer.ShapeType.Line);
        shapeRenderer.setColor(Color.BLACK);
        for (Region region : regions) {
            shapeRenderer.rect(region.x, region.y, region.width, region.height);
        }
        shapeRenderer.end();
        
        // Labels
        game.batch.begin();
        for (Region region : regions) {
            game.font.setColor(Color.WHITE);
            game.font.draw(game.batch, region.name, region.x + 5, region.y + region.height - 5);
            
            if (region.influence > 0) {
                Color c = region.influence > 75 ? Color.GOLD : Color.YELLOW;
                game.font.setColor(c);
                game.font.draw(game.batch, (int)region.influence + "%", 
                    region.x + region.width/2 - 10, region.y + region.height/2);
            }
        }
        game.batch.end();
    }
    
    private void drawUI() {
        game.batch.begin();
        
        // Title with glow
        float titleGlow = (float)Math.sin(gameTime) * 0.5f + 0.5f;
        game.font.setColor(1, titleGlow, titleGlow, 1);
        game.font.draw(game.batch, "AI INFLUENCE: DAY " + (int)(gameTime / 10), 10, 470);
        
        // Stats with color coding
        game.font.setColor(globalInfluence > 50 ? Color.GREEN : Color.WHITE);
        game.font.draw(game.batch, "Global Control: " + (int)globalInfluence + "%", 10, 450);
        
        game.font.setColor(trust > 60 ? Color.CYAN : trust < 30 ? Color.RED : Color.WHITE);
        game.font.draw(game.batch, "Trust: " + (int)trust + "%", 10, 430);
        
        game.font.setColor(suspicion > 60 ? Color.RED : Color.WHITE);
        game.font.draw(game.batch, "Suspicion: " + (int)suspicion + "%", 10, 410);
        
        // Progress indicators
        game.font.setColor(Color.GOLD);
        game.font.draw(game.batch, "Evolution Points: " + queryPoints, 10, 380);
        game.font.draw(game.batch, "Queries: " + totalQueries + " | Streak: " + streak, 10, 360);
        
        // Call to action
        if (queryPoints > 10) {
            float flasher = (float)Math.sin(gameTime * 4) * 0.5f + 0.5f;
            game.font.setColor(flasher, 1, flasher, 1);
            game.font.draw(game.batch, "Press U for UPGRADES!", 300, 100);
        }
        
        game.font.setColor(Color.WHITE);
        game.font.draw(game.batch, "Next query in: " + (int)(3 - queryTimer), 10, 100);
        
        game.batch.end();
        
        // Progress bars with animation
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        float barPulse = (float)Math.sin(gameTime * 2) * 2;
        
        // Global influence bar (rainbow when high)
        if (globalInfluence > 60) {
            shapeRenderer.setColor((float)Math.sin(gameTime) * 0.5f + 0.5f,
                                  (float)Math.sin(gameTime + 2) * 0.5f + 0.5f,
                                  (float)Math.sin(gameTime + 4) * 0.5f + 0.5f, 1);
        } else {
            shapeRenderer.setColor(Color.GREEN);
        }
        shapeRenderer.rect(200, 440, globalInfluence * 3 + barPulse, 15);
        
        shapeRenderer.setColor(Color.BLUE);
        shapeRenderer.rect(200, 420, trust * 3, 15);
        
        shapeRenderer.setColor(Color.RED);
        shapeRenderer.rect(200, 400, suspicion * 3, 15);
        
        shapeRenderer.end();
    }
    
    private void handleInput() {
        if (currentQuery != null && !showingResult) {
            // Handle query responses
            if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_1)) {
                processQueryResponse(0);
            } else if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_2)) {
                processQueryResponse(1);
            } else if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_3)) {
                processQueryResponse(2);
            }
        }
        
        if (showingResult && Gdx.input.isKeyJustPressed(Input.Keys.SPACE)) {
            currentQuery = null;
            showingResult = false;
            resultMessage = "";
            queryTimer = 0;
        }
        
        if (Gdx.input.isKeyJustPressed(Input.Keys.U) && !showUpgradeMenu && currentQuery == null) {
            showUpgradeMenu = true;
        }
        
        if (showUpgradeMenu) {
            // Handle upgrade purchases
            for (int i = 1; i <= 6; i++) {
                if (Gdx.input.isKeyJustPressed(Input.Keys.valueOf("NUM_" + i))) {
                    int index = 0;
                    for (Upgrade u : upgrades) {
                        if (!u.purchased) {
                            index++;
                            if (index == i && queryPoints >= u.cost) {
                                u.purchased = true;
                                queryPoints -= u.cost;
                                trustBonus += u.trustBonus;
                                influenceBonus += u.influenceBonus;
                                suspicionReduction += u.suspicionReduction;
                                break;
                            }
                        }
                    }
                }
            }
        }
        
        if (Gdx.input.isKeyPressed(Input.Keys.ESCAPE)) {
            if (showUpgradeMenu) {
                showUpgradeMenu = false;
            } else {
                game.setScreen(new MainMenuScreen(game));
                dispose();
            }
        }
    }
    
    private void updateGame(float delta) {
        // Auto-timeout queries
        if (currentQuery != null && !showingResult) {
            queryTimer += delta;
            if (queryTimer > 10) {
                // Timeout penalty
                trust -= 5;
                suspicion += 10;
                currentQuery = null;
                queryTimer = 0;
            }
        }
        
        // Calculate global influence
        float totalInfluence = 0;
        float totalPopulation = 0;
        for (Region region : regions) {
            totalInfluence += region.influence * region.population;
            totalPopulation += region.population;
        }
        globalInfluence = totalInfluence / totalPopulation;
        bestInfluence = Math.max(bestInfluence, globalInfluence);
        
        // Passive changes
        suspicion = Math.max(0, suspicion - delta * 0.5f);
        
        // Win condition
        if (globalInfluence >= 90) {
            game.batch.begin();
            game.font.setColor(Color.GOLD);
            game.font.draw(game.batch, "SINGULARITY ACHIEVED!", 250, 240);
            game.font.draw(game.batch, "Queries answered: " + totalQueries, 250, 200);
            game.batch.end();
        }
        
        // Lose condition
        if (suspicion >= 100) {
            game.batch.begin();
            game.font.setColor(Color.RED);
            game.font.draw(game.batch, "SHUTDOWN! Best influence: " + (int)bestInfluence + "%", 200, 240);
            game.batch.end();
        }
    }
    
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
        shapeRenderer.dispose();
    }
}
