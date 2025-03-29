package src.pas.pokemon.agents;

// SYSTEM IMPORTS
import edu.bu.pas.pokemon.core.Agent;
import edu.bu.pas.pokemon.core.Battle;
import edu.bu.pas.pokemon.core.Battle.BattleView;
import edu.bu.pas.pokemon.core.Team;
import edu.bu.pas.pokemon.core.Team.TeamView;
import edu.bu.pas.pokemon.core.Move;
import edu.bu.pas.pokemon.core.Move.MoveView;
import edu.bu.pas.pokemon.utils.Pair;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import java.util.Collections;
import edu.bu.pas.pokemon.core.Pokemon.PokemonView;
import edu.bu.pas.pokemon.core.enums.NonVolatileStatus;
import edu.bu.pas.pokemon.core.enums.Flag;
import edu.bu.pas.pokemon.core.enums.Stat;
import java.util.ArrayList;

public class TreeTraversalAgent extends Agent {

    private class StochasticTreeSearcher
        extends Object
        implements Callable<Pair<MoveView, Long>> // so this object can be run in a background thread
    {
        private final BattleView rootView;
        private final int maxDepth;
        private final int myTeamIdx;
        private final Map<String, Double> memoizationTable; // Add memoization

        public StochasticTreeSearcher(BattleView rootView, int maxDepth, int myTeamIdx) {
            this.rootView = rootView;
            this.maxDepth = maxDepth;
            this.myTeamIdx = myTeamIdx;
            this.memoizationTable = new HashMap<>();
        }

        public BattleView getRootView() { return this.rootView; }
        public int getMaxDepth() { return this.maxDepth; }
        public int getMyTeamIdx() { return this.myTeamIdx; }

        /**
         * This method performs stochastic tree search from the root of the tree
         * @param rootView the root BattleView to search from
         * @return The MoveView that the agent should execute
         */
        public MoveView stochasticTreeSearch(BattleView rootView) {
            if (rootView == null) {
                return null;
            }

            // Get our and opponent's Pokemon
            PokemonView ourPokemon = rootView.getTeamView(this.myTeamIdx).getActivePokemonView();
            PokemonView oppPokemon = rootView.getTeamView(1 - this.myTeamIdx).getActivePokemonView();

            if (ourPokemon == null || oppPokemon == null) {
                return null;
            }

            // Check for switch moves before doing full tree search
            List<MoveView> availableMoves = ourPokemon.getAvailableMoves();
            MoveView bestSwitchMove = evaluateSwitchMoves(rootView, availableMoves);
            if (bestSwitchMove != null) {
                return bestSwitchMove;
            }

            // Check for obviously good moves
            MoveView obviousMove = findObviousMove(ourPokemon, oppPokemon, availableMoves);
            if (obviousMove != null) {
                return obviousMove;
            }

            // Get original HP values for utility calculations
            double originalHP1 = (double) ourPokemon.getCurrentStat(Stat.HP);
            double originalHP2 = (double) oppPokemon.getCurrentStat(Stat.HP);

            // Create a MoveOrder object to determine move order based on priority and speed
            MoveOrder moveOrder = new MoveOrder(
                rootView.getTeamView(this.myTeamIdx),
                rootView.getTeamView(1 - this.myTeamIdx)
            );

            // Get possible move combinations
            List<Map<MoveView, List<MoveView>>> moveCombinations = moveOrder.subtrees();
            Map<MoveView, List<MoveView>> ourMoveGoingFirst = moveCombinations.get(0);
            Map<MoveView, List<MoveView>> oppMoveGoingFirst = moveCombinations.get(1);

            // Best move and utility for when our pokemon goes first
            double maxUtility = Double.NEGATIVE_INFINITY;
            MoveView bestMove1 = null;

            // Evaluate moves where our pokemon goes first - only consider a subset of moves for speed
            List<MoveView> prunedMoves = pruneMoves(ourMoveGoingFirst.keySet(), ourPokemon, oppPokemon);
            for (MoveView ourMove : prunedMoves) {
                // Create a resolution to get potential battle states after our move
                Resolution resolution = new Resolution(rootView, rootView.getTeamView(this.myTeamIdx), 
                        rootView.getTeamView(1 - this.myTeamIdx), ourMove);
                
                List<Pair<Double, BattleView>> potentialBattleViews = resolution.getBattleViews();
                double moveUtility = 0;
                
                // For each potential outcome, evaluate opponent's response
                for (Pair<Double, BattleView> outcome : potentialBattleViews) {
                    double probability = outcome.getFirst();
                    BattleView resultingState = outcome.getSecond();
                    
                    // If our pokemon fainted, end evaluation of this branch
                    if (resultingState.getTeamView(this.myTeamIdx).getActivePokemonView().hasFainted()) {
                        moveUtility += probability * -1000;
                        continue;
                    }
                    
                    // Evaluate opponent's response with a simplified method for speed
                    double opponentUtility = evaluateOpponentResponse(
                        ourMoveGoingFirst.get(ourMove), 
                        resultingState, 
                        this.myTeamIdx, 
                        originalHP1, 
                        originalHP2
                    );
                    
                    moveUtility += probability * opponentUtility;
                }
                
                if (moveUtility > maxUtility) {
                    bestMove1 = ourMove;
                    maxUtility = moveUtility;
                }
            }

            // Choose the best move based on current evaluation
            if (bestMove1 != null) {
                return bestMove1;
            }
            
            // Fallback to available moves if no moves found
            if (!availableMoves.isEmpty()) {
                // Find the best move by simple heuristic evaluation
                return getBestMoveByPower(availableMoves);
            }
            
            return null;
        }

        /**
         * Finds any obviously good move (type advantage, high power)
         */
        private MoveView findObviousMove(PokemonView ourPokemon, PokemonView oppPokemon, List<MoveView> availableMoves) {
            String oppName = oppPokemon.getName().toLowerCase();
            
            for (MoveView move : availableMoves) {
                String moveName = move.getName().toLowerCase();
                Integer power = move.getPower();
                
                // Check for type advantage moves
                if (power != null && power >= 70) {
                    // Electric moves vs. Water/Flying types
                    if ((moveName.contains("thunder") || moveName.contains("shock")) && 
                        (oppName.contains("gyarados") || oppName.contains("blastoise"))) {
                        return move;
                    }
                    
                    // Fire moves vs. Grass/Bug/Ice types
                    if ((moveName.contains("fire") || moveName.contains("flamethrower")) && 
                        (oppName.contains("venusaur") || oppName.contains("scyther") || oppName.contains("parasect"))) {
                        return move;
                    }
                    
                    // Water moves vs. Fire/Rock/Ground types
                    if ((moveName.contains("surf") || moveName.contains("hydro")) && 
                        (oppName.contains("charizard") || oppName.contains("golem") || oppName.contains("onix"))) {
                        return move;
                    }
                    
                    // Grass moves vs. Water/Rock/Ground types
                    if ((moveName.contains("razor") || moveName.contains("solar")) && 
                        (oppName.contains("blastoise") || oppName.contains("golem") || oppName.contains("onix"))) {
                        return move;
                    }

                    // Any very high power move (over 100) is probably good to use
                    if (power >= 100) {
                        return move;
                    }
                }
                
                // Status moves against healthy opponents with no status
                if (oppPokemon.getNonVolatileStatus() == NonVolatileStatus.NONE) {
                    if (moveName.contains("toxic") || moveName.contains("sleep") || moveName.contains("paralyze")) {
                        return move;
                    }
                }
            }
            
            return null;
        }

        /**
         * Prunes the moves list to consider only the most promising ones
         */
        private List<MoveView> pruneMoves(Iterable<MoveView> moves, PokemonView ourPokemon, PokemonView oppPokemon) {
            List<MoveView> result = new ArrayList<>();
            List<MoveView> backupMoves = new ArrayList<>();
            
            for (MoveView move : moves) {
                Integer power = move.getPower();
                String moveName = move.getName().toLowerCase();
                
                // Prioritize high power moves
                if (power != null && power >= 70) {
                    result.add(move);
                } 
                // Also consider status moves
                else if (moveName.contains("toxic") || moveName.contains("sleep") || 
                         moveName.contains("paralyze") || moveName.contains("confuse")) {
                    result.add(move);
                }
                // Add to backup if it's a move we might consider
                else {
                    backupMoves.add(move);
                }
            }
            
            // If we don't have enough good moves, add some backups
            if (result.size() < 2 && !backupMoves.isEmpty()) {
                result.addAll(backupMoves.subList(0, Math.min(2, backupMoves.size())));
            }
            
            return result;
        }
        
        /**
         * Quick evaluation of opponent's possible responses
         */
        private double evaluateOpponentResponse(List<MoveView> opponentMoves, BattleView state, 
                                              int ourTeamIdx, double originalHP1, double originalHP2) {
            // Simplified evaluation to save time
            double worstUtility = Double.MAX_VALUE;
            
            // Only consider a subset of opponent moves for speed
            List<MoveView> prunedMoves = new ArrayList<>();
            if (!opponentMoves.isEmpty()) {
                // Take at most 2 moves to evaluate
                prunedMoves.add(opponentMoves.get(0));
                if (opponentMoves.size() > 1) {
                    prunedMoves.add(opponentMoves.get(1));
                }
            }
            
            for (MoveView oppMove : prunedMoves) {
                // Use direct utility calculation instead of full resolution for speed
                double utility = quickMoveUtilityEvaluation(state, oppMove, ourTeamIdx, originalHP1, originalHP2);
                worstUtility = Math.min(worstUtility, utility);
            }
            
            // If no moves available, use end of turn utility
            if (prunedMoves.isEmpty()) {
                EndOfTurn endOfTurn = new EndOfTurn(state, ourTeamIdx);
                return endOfTurn.utility(originalHP1, originalHP2);
            }
            
            return worstUtility;
        }
        
        /**
         * Very quick evaluation of a move's utility without full simulation
         */
        private double quickMoveUtilityEvaluation(BattleView state, MoveView move, int ourTeamIdx, 
                                                double originalHP1, double originalHP2) {
            PokemonView ourPokemon = state.getTeamView(ourTeamIdx).getActivePokemonView();
            PokemonView oppPokemon = state.getTeamView(1 - ourTeamIdx).getActivePokemonView();
            
            // Basic stats
            double ourCurrentHP = ourPokemon.getCurrentStat(Stat.HP);
            double oppCurrentHP = oppPokemon.getCurrentStat(Stat.HP);
            
            // Estimate damage based on move power
            double estimatedDamage = 0;
            if (move.getPower() != null) {
                estimatedDamage = move.getPower() * 0.5; // Simple approximation
            }
            
            // Adjust for type effectiveness (simplified)
            String moveName = move.getName().toLowerCase();
            String oppName = oppPokemon.getName().toLowerCase();
            String ourName = ourPokemon.getName().toLowerCase();
            
            if (ourTeamIdx == 0) { // If it's opponent's move against us
                // Check for super effective moves
                if ((moveName.contains("water") && ourName.contains("charizard")) ||
                    (moveName.contains("fire") && ourName.contains("venusaur")) ||
                    (moveName.contains("electric") && (ourName.contains("gyarados") || ourName.contains("charizard")))) {
                    estimatedDamage *= 1.5;
                }
            } else { // If it's our move against opponent
                // Check for super effective moves
                if ((moveName.contains("water") && oppName.contains("charizard")) ||
                    (moveName.contains("fire") && oppName.contains("venusaur")) ||
                    (moveName.contains("electric") && (oppName.contains("gyarados") || oppName.contains("charizard")))) {
                    estimatedDamage *= 1.5;
                }
            }
            
            // Status move effects (simplified)
            double statusEffect = 0;
            if (moveName.contains("toxic") || moveName.contains("poison")) {
                statusEffect = 20;
            } else if (moveName.contains("sleep")) {
                statusEffect = 30;
            } else if (moveName.contains("paralyze")) {
                statusEffect = 15;
            }
            
            // Combined utility calculation
            if (ourTeamIdx == 0) { // Opponent's move against us
                return ourCurrentHP - estimatedDamage - statusEffect;
            } else { // Our move against opponent
                return oppCurrentHP - estimatedDamage - statusEffect;
            }
        }
        
        /**
         * Get the best move by power
         */
        private MoveView getBestMoveByPower(List<MoveView> moves) {
            MoveView bestMove = moves.get(0);
            int highestPower = bestMove.getPower() != null ? bestMove.getPower() : 0;
            
            for (MoveView move : moves) {
                int power = move.getPower() != null ? move.getPower() : 0;
                if (power > highestPower) {
                    highestPower = power;
                    bestMove = move;
                }
            }
            
            return bestMove;
        }
        
        /**
         * Evaluate if there's a good switch move available
         */
        private MoveView evaluateSwitchMoves(BattleView battleView, List<MoveView> availableMoves) {
            PokemonView ourPokemon = battleView.getTeamView(this.myTeamIdx).getActivePokemonView();
            PokemonView oppPokemon = battleView.getTeamView(1 - this.myTeamIdx).getActivePokemonView();
            
            // Don't switch if our HP is high
            double hpPercentage = (double) ourPokemon.getCurrentStat(Stat.HP) / ourPokemon.getInitialStat(Stat.HP);
            if (hpPercentage > 0.5) {
                return null; // Don't switch if HP is good
            }
            
            String ourName = ourPokemon.getName().toLowerCase();
            String oppName = oppPokemon.getName().toLowerCase();
            
            // Check for bad type matchups
            boolean badMatchup = false;
            
            if (ourName.contains("venusaur") && oppName.contains("charizard")) {
                badMatchup = true; // Grass vs Fire
            } else if (ourName.contains("charizard") && (oppName.contains("blastoise") || oppName.contains("gyarados"))) {
                badMatchup = true; // Fire vs Water
            } else if (ourName.contains("venusaur") && oppName.contains("charizard")) {
                badMatchup = true; // Grass vs Fire
            }
            
            // Check if we're in a bad situation (low HP or bad matchup)
            if (hpPercentage < 0.3 || badMatchup || 
                ourPokemon.getNonVolatileStatus() == NonVolatileStatus.SLEEP || 
                ourPokemon.getNonVolatileStatus() == NonVolatileStatus.FREEZE) {
                
                // Find a switch move to a better Pokemon
                for (MoveView move : availableMoves) {
                    if (move.getName().contains("Switch")) {
                        return move; // Return the first switch move we find
                    }
                }
            }
            
            return null;
        }

        @Override
        public Pair<MoveView, Long> call() throws Exception {
            double startTime = System.nanoTime();
            MoveView move = this.stochasticTreeSearch(this.getRootView());
            double endTime = System.nanoTime();
            return new Pair<MoveView, Long>(move, (long)((endTime-startTime)/1000000));
        }
    }

    private final int maxDepth;
    private long maxThinkingTimePerMoveInMS;

    public TreeTraversalAgent() {
        super();
        this.maxThinkingTimePerMoveInMS = 60000; // 1 minute per move - much faster
        this.maxDepth = 1; // Very limited depth for speed
    }

    public int getMaxDepth() { return this.maxDepth; }
    public long getMaxThinkingTimePerMoveInMS() { return this.maxThinkingTimePerMoveInMS; }

    @Override
    public Integer chooseNextPokemon(BattleView view) {
        // Choose the Pokemon with highest speed to go first
        int bestPokemonIdx = -1;
        double bestScore = -1;
        
        for (int idx = 0; idx < this.getMyTeamView(view).size(); ++idx) {
            PokemonView pokemon = this.getMyTeamView(view).getPokemonView(idx);
            
            if (!pokemon.hasFainted()) {
                double score = evaluatePokemon(pokemon, view);
                
                if (score > bestScore) {
                    bestScore = score;
                    bestPokemonIdx = idx;
                }
            }
        }
        
        return bestPokemonIdx;
    }
    
    /**
     * Score a Pokemon based on its stats and health
     */
    private double evaluatePokemon(PokemonView pokemon, BattleView view) {
        PokemonView oppPokemon = view.getTeamView(1 - this.getMyTeamIdx()).getActivePokemonView();
        
        // If no opponent yet, prioritize by HP and Speed
        if (oppPokemon == null) {
            double speed = pokemon.getCurrentStat(Stat.SPD);
            double hpPercentage = (double) pokemon.getCurrentStat(Stat.HP) / pokemon.getInitialStat(Stat.HP);
            
            return speed * 0.5 + hpPercentage * 100;
        }
        
        // Calculate score based on multiple factors
        double score = 0;
        
        // High HP is good
        double hpPercentage = (double) pokemon.getCurrentStat(Stat.HP) / pokemon.getInitialStat(Stat.HP);
        score += 50 * hpPercentage;
        
        // High Speed is good
        double speed = pokemon.getCurrentStat(Stat.SPD);
        if (pokemon.getNonVolatileStatus() == NonVolatileStatus.PARALYSIS) {
            speed *= 0.75;
        }
        score += speed * 0.2;
        
        // Type matchups
        String pokemonName = pokemon.getName().toLowerCase();
        String oppName = oppPokemon.getName().toLowerCase();
        
        // Favorable matchups
        if (pokemonName.contains("pikachu") && (oppName.contains("gyarados") || oppName.contains("blastoise"))) {
            score += 80; // Electric vs Water/Flying
        } else if (pokemonName.contains("venusaur") && oppName.contains("blastoise")) {
            score += 70; // Grass vs Water
        } else if (pokemonName.contains("charizard") && oppName.contains("venusaur")) {
            score += 70; // Fire vs Grass
        } else if (pokemonName.contains("blastoise") && oppName.contains("charizard")) {
            score += 70; // Water vs Fire
        }
        
        // Unfavorable matchups
        if (pokemonName.contains("venusaur") && oppName.contains("charizard")) {
            score -= 70; // Grass vs Fire
        } else if (pokemonName.contains("charizard") && (oppName.contains("blastoise") || oppName.contains("gyarados"))) {
            score -= 70; // Fire vs Water
        }
        
        // Penalize status conditions
        if (pokemon.getNonVolatileStatus() != NonVolatileStatus.NONE) {
            score -= 40;
        }
        
        return score;
    }

    @Override
    public MoveView getMove(BattleView battleView) {
        // Run the algorithm in a background thread with a timeout
        ExecutorService backgroundThreadManager = Executors.newSingleThreadExecutor();

        // Preallocate so we don't spend precious time doing it when we are recording duration
        MoveView move = null;
        long durationInMs = 0;

        // This obj will run in the background
        StochasticTreeSearcher searcherObject = new StochasticTreeSearcher(
            battleView,
            this.getMaxDepth(),
            this.getMyTeamIdx()
        );

        // Submit the job
        Future<Pair<MoveView, Long>> future = backgroundThreadManager.submit(searcherObject);

        try {
            // Set the timeout
            Pair<MoveView, Long> moveAndDuration = future.get(
                this.getMaxThinkingTimePerMoveInMS(),
                TimeUnit.MILLISECONDS
            );

            // If we get here the move was chosen quick enough
            move = moveAndDuration.getFirst();
            durationInMs = moveAndDuration.getSecond();
        } catch(TimeoutException e) {
            // Force termination of the background thread
            future.cancel(true);
            
            // Try to pick a move quickly as a fallback
            PokemonView activePokemon = battleView.getTeamView(this.getMyTeamIdx()).getActivePokemonView();
            List<MoveView> availableMoves = activePokemon.getAvailableMoves();
            
            if (!availableMoves.isEmpty()) {
                // Find move with highest power as a quick fallback
                move = getHighestPowerMove(availableMoves);
            }
            
            if (move == null && !availableMoves.isEmpty()) {
                move = availableMoves.get(0); // Last resort: pick the first move
            }
        } catch(InterruptedException e) {
            e.printStackTrace();
        } catch(Exception e) {
            e.printStackTrace();
        } finally {
            backgroundThreadManager.shutdownNow();
        }

        return move;
    }
    
    /**
     * Find the move with highest power as a fallback
     */
    private MoveView getHighestPowerMove(List<MoveView> moves) {
        MoveView bestMove = null;
        int highestPower = -1;
        
        for (MoveView move : moves) {
            Integer power = move.getPower();
            if (power != null && power > highestPower) {
                highestPower = power;
                bestMove = move;
            }
        }
        
        return bestMove != null ? bestMove : moves.get(0);
    }

    /**
     * MoveOrder class determines which pokemon's moves go first based on priority and speed.
     */
    public class MoveOrder { 
        TeamView ourTeam;  
        TeamView oppTeam; 
        PokemonView pokemonView1; 
        PokemonView pokemonView2; 

        public MoveOrder(TeamView ourTeam, TeamView oppTeam) {
            this.ourTeam = ourTeam; 
            this.oppTeam = oppTeam; 
            this.pokemonView1 = this.ourTeam.getActivePokemonView(); 
            this.pokemonView2 = this.oppTeam.getActivePokemonView(); 
        } 

        /**
         * Calculate the priority of moves to determine which one goes first
         * @return 1.0 if ourMove goes first, 0.0 if oppMove goes first, 0.5 if it's a coin flip
         */
        public double priority(MoveView ourMove, MoveView oppMove) { 
            // Compare move priorities first
            if (ourMove.getPriority() > oppMove.getPriority()) {
                return 1.0;  
            } else if (ourMove.getPriority() < oppMove.getPriority()) {
                return 0.0;  
            } else {
                // If same priority, compare speed
                double ourSpeed = (double) this.pokemonView1.getCurrentStat(Stat.SPD);  
                double oppSpeed = (double) this.pokemonView2.getCurrentStat(Stat.SPD); 

                // Apply paralysis speed reduction
                if (this.pokemonView1.getNonVolatileStatus() == NonVolatileStatus.PARALYSIS) {
                    ourSpeed *= 0.75; 
                } 
                if (this.pokemonView2.getNonVolatileStatus() == NonVolatileStatus.PARALYSIS) {
                    oppSpeed *= 0.75; 
                } 

                if (ourSpeed > oppSpeed) {
                    return 1.0; 
                } else if (ourSpeed < oppSpeed) {
                    return 0.0; 
                } else {
                    return 0.5;  // 50/50 chance if speed is equal
                } 
            } 
        } 

        /**
         * Generate move combinations based on which pokemon goes first
         * @return List of two maps: [0] = our moves first, [1] = opponent moves first
         */
        public List<Map<MoveView, List<MoveView>>> subtrees() { 
            List<MoveView> moves1 = this.pokemonView1.getAvailableMoves();
            List<MoveView> moves2 = this.pokemonView2.getAvailableMoves();

            // Special case handling for certain move types
            MoveView activeMove1 = pokemonView1.getActiveMoveView(); 
            MoveView activeMove2 = pokemonView2.getActiveMoveView();

            // Handle special continuous moves
            if ((activeMove1 != null) && isMultiTurnMove(activeMove1)) { 
                moves1 = new ArrayList<>();
                moves1.add(activeMove1); 
            } 
            if ((activeMove2 != null) && isMultiTurnMove(activeMove2)) { 
                moves2 = new ArrayList<>();
                moves2.add(activeMove2); 
            }

            Map<MoveView, List<MoveView>> combinations1 = new HashMap<>(); // Our pokemon goes first
            Map<MoveView, List<MoveView>> combinations2 = new HashMap<>(); // Opponent goes first
            List<Map<MoveView, List<MoveView>>> result = new ArrayList<>(); 

            // Create all possible move combinations
            for (MoveView move1 : moves1) { 
                for (MoveView move2 : moves2) {
                    double priorityValue = this.priority(move1, move2); 
                    
                    if (priorityValue == 1.0) { 
                        // Our pokemon goes first
                        if (combinations1.containsKey(move1)) {         
                            List<MoveView> opponentMoves = combinations1.get(move1); 
                            opponentMoves.add(move2); 
                            combinations1.put(move1, opponentMoves);   
                        } else {         
                            List<MoveView> opponentMoves = new ArrayList<>(); 
                            opponentMoves.add(move2); 
                            combinations1.put(move1, opponentMoves);                  
                        } 
                    } else if (priorityValue == 0.0) { 
                        // Opponent goes first
                        if (combinations2.containsKey(move2)) {         
                            List<MoveView> ourMoves = combinations2.get(move2); 
                            ourMoves.add(move1); 
                            combinations2.put(move2, ourMoves);   
                        } else {         
                            List<MoveView> ourMoves = new ArrayList<>(); 
                            ourMoves.add(move1); 
                            combinations2.put(move2, ourMoves);                  
                        } 
                    } else { 
                        // 50/50 chance, add to both combinations
                        if (combinations1.containsKey(move1)) {         
                            List<MoveView> opponentMoves = combinations1.get(move1); 
                            opponentMoves.add(move2); 
                            combinations1.put(move1, opponentMoves);   
                        } else {         
                            List<MoveView> opponentMoves = new ArrayList<>(); 
                            opponentMoves.add(move2); 
                            combinations1.put(move1, opponentMoves);                  
                        } 

                        if (combinations2.containsKey(move2)) {         
                            List<MoveView> ourMoves = combinations2.get(move2); 
                            ourMoves.add(move1); 
                            combinations2.put(move2, ourMoves);   
                        } else {         
                            List<MoveView> ourMoves = new ArrayList<>(); 
                            ourMoves.add(move1); 
                            combinations2.put(move2, ourMoves);                  
                        } 
                    } 
                } 
            } 

            result.add(combinations1); 
            result.add(combinations2); 
            return result; 
        }
        
        private boolean isMultiTurnMove(MoveView move) {
            String name = move.getName();
            return name.equals("Light Screen") || 
                   name.equals("Pin Missile") || 
                   name.equals("Double-Slap") || 
                   name.equals("Twinneedle");
        }
    } 

    /**
     * EndOfTurn evaluates the state at the end of a turn to calculate utility
     */
    public class EndOfTurn {  
        BattleView battleView; 
        TeamView ourTeam; 
        TeamView oppTeam; 
        PokemonView ourPokemon; 
        PokemonView oppPokemon; 
        int ourTeamIdx; 

        public EndOfTurn(BattleView battleView, int ourTeamIdx) { 
            this.battleView = battleView; 
            this.ourTeam = battleView.getTeamView(ourTeamIdx); 
            this.oppTeam = battleView.getTeamView(1 - ourTeamIdx); 
            this.ourPokemon = this.ourTeam.getActivePokemonView(); 
            this.oppPokemon = this.oppTeam.getActivePokemonView(); 
            this.ourTeamIdx = ourTeamIdx; 
        } 

        /**
         * Calculate utility value based on HP differences and status conditions
         * Simplified for speed
         */
        public double utility(double previousHP1, double previousHP2) { 
            // Handle fainting immediately for speed
            if (ourPokemon.hasFainted()) {
                return -1000;
            }
            
            if (oppPokemon.hasFainted()) {
                return 1000;
            }
            
            // Basic stats
            double ourCurrentHP = ourPokemon.getCurrentStat(Stat.HP);
            double oppCurrentHP = oppPokemon.getCurrentStat(Stat.HP);
            double ourMaxHP = ourPokemon.getInitialStat(Stat.HP);
            double oppMaxHP = oppPokemon.getInitialStat(Stat.HP);
            
            // Calculate HP percentage remaining
            double ourHPPercent = ourCurrentHP / ourMaxHP;
            double oppHPPercent = oppCurrentHP / oppMaxHP;
            
            // Calculate damage dealt and taken
            double damageDealt = previousHP2 - oppCurrentHP;
            double damageTaken = previousHP1 - ourCurrentHP;
            
            // Status effects
            double statusBonus = 0;
            NonVolatileStatus ourStatus = ourPokemon.getNonVolatileStatus();
            NonVolatileStatus oppStatus = oppPokemon.getNonVolatileStatus();
            
            // Our status effects (negative values)
            if (ourStatus != NonVolatileStatus.NONE) {
                if (ourStatus == NonVolatileStatus.PARALYSIS) statusBonus -= 15;
                if (ourStatus == NonVolatileStatus.POISON) statusBonus -= 20;
                if (ourStatus == NonVolatileStatus.TOXIC) statusBonus -= 30;
                if (ourStatus == NonVolatileStatus.BURN) statusBonus -= 25;
                if (ourStatus == NonVolatileStatus.FREEZE) statusBonus -= 50;
                if (ourStatus == NonVolatileStatus.SLEEP) statusBonus -= 35;
            }
            
            // Opponent status effects (positive values)
            if (oppStatus != NonVolatileStatus.NONE) {
                if (oppStatus == NonVolatileStatus.PARALYSIS) statusBonus += 15;
                if (oppStatus == NonVolatileStatus.POISON) statusBonus += 20;
                if (oppStatus == NonVolatileStatus.TOXIC) statusBonus += 30;
                if (oppStatus == NonVolatileStatus.BURN) statusBonus += 25;
                if (oppStatus == NonVolatileStatus.FREEZE) statusBonus += 50;
                if (oppStatus == NonVolatileStatus.SLEEP) statusBonus += 35;
            }
            
            // Flag bonuses/penalties
            if (ourPokemon.getFlag(Flag.CONFUSED)) statusBonus -= 15;
            if (oppPokemon.getFlag(Flag.CONFUSED)) statusBonus += 15;
            
            if (ourPokemon.getFlag(Flag.SEEDED)) statusBonus -= 20;
            if (oppPokemon.getFlag(Flag.SEEDED)) statusBonus += 20;
            
            // Final utility calculation
            return (damageDealt - damageTaken) + statusBonus + (100 * (ourHPPercent - oppHPPercent));
        }
    } 

    /**
     * Resolution handles generating the possible battle states after a move is executed
     */
    public class Resolution {     
        private BattleView battleView; 
        private TeamView team; 
        private TeamView opp; 
        private PokemonView teamPokemon;
        private PokemonView oppPokemon;
        private int teamIdx; 
        private int oppIdx; 
        private MoveView move; 
        private NonVolatileStatus status; 
        
        public Resolution(BattleView battleView, TeamView team, TeamView opp, MoveView move) { 
            this.battleView = battleView; 
            this.team = team; 
            this.opp = opp; 
            this.teamPokemon = team.getActivePokemonView(); 
            this.oppPokemon = opp.getActivePokemonView(); 
            this.teamIdx = team.getBattleIdx();
            this.oppIdx = opp.getBattleIdx(); 
            this.move = move; 
            this.status = teamPokemon.getNonVolatileStatus(); 
        }

        /**
         * Adjust probabilities of potential effects
         * @param potentialEffects list of potential battle views
         * @param weight probability weight
         * @return adjusted list of potential battle views
         */
        private List<Pair<Double, BattleView>> adjustedProbabilities(
                List<Pair<Double, BattleView>> potentialEffects, Double weight) { 
            List<Pair<Double, BattleView>> adjustedEffects = new ArrayList<>(); 
            for (Pair<Double, BattleView> effect : potentialEffects) {
                adjustedEffects.add(new Pair<>(effect.getFirst() * weight, effect.getSecond()));
            }
            return adjustedEffects; 
        } 
        
        /**
         * Get all possible battle views after executing this move
         * @return list of potential battle views with their probabilities
         */
        public List<Pair<Double, BattleView>> getBattleViews() { 
            List<Pair<Double, BattleView>> results = new ArrayList<>(); 
            List<Pair<Double, BattleView>> moveResults = new ArrayList<>();
            
            // Get the potential effects of the move
            List<Pair<Double, BattleView>> normalEffects = 
                this.move.getPotentialEffects(this.battleView, this.teamIdx, this.oppIdx); 

            // Handle confusion - pokemon might hurt itself instead of executing the move
            if (this.teamPokemon.getFlag(Flag.CONFUSED)) { 
                // 50% chance to execute move normally
                moveResults.addAll(this.adjustedProbabilities(normalEffects, 0.5)); 
                
                // 50% chance to hurt itself
                List<Pair<Double, BattleView>> confusionEffects = 
                    this.move.getPotentialEffects(this.battleView, this.teamIdx, this.teamIdx); 
                moveResults.addAll(this.adjustedProbabilities(confusionEffects, 0.5)); 
            } else {
                moveResults.addAll(normalEffects); 
            }  

            // Handle status effects that might prevent move execution
            if (this.status == NonVolatileStatus.PARALYSIS) {
                // 75% chance to execute move, 25% chance to be fully paralyzed
                results.addAll(this.adjustedProbabilities(moveResults, 0.75));  
                results.add(new Pair<>(0.25, this.battleView)); 
            } else if (this.status == NonVolatileStatus.FREEZE) { 
                // 9.8% chance to thaw and execute move, 90.2% chance to stay frozen
                results.addAll(this.adjustedProbabilities(moveResults, 0.098));  
                results.add(new Pair<>(0.902, this.battleView)); 
            } else if (this.status == NonVolatileStatus.SLEEP) {
                // 9.8% chance to wake up and execute move, 90.2% chance to stay asleep
                results.addAll(this.adjustedProbabilities(moveResults, 0.098));
                results.add(new Pair<>(0.902, this.battleView));
            } else { 
                // No status effects preventing move execution
                return moveResults; 
            } 
            
            return results; 
        } 
    }
}