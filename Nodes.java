package src.pas.pokemon.agents;


// SYSTEM IMPORTS....feel free to add your own imports here! You may need/want to import more from the .jar!
import edu.bu.pas.pokemon.core.Agent;
import edu.bu.pas.pokemon.core.Battle;
import edu.bu.pas.pokemon.core.Battle.BattleView;
import edu.bu.pas.pokemon.core.Team;
import edu.bu.pas.pokemon.core.Team.TeamView;
import edu.bu.pas.pokemon.core.Move;
import edu.bu.pas.pokemon.core.Move.MoveView;
import edu.bu.pas.pokemon.utils.Pair;


import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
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


// JAVA PROJECT IMPORTS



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

    public double priority(MoveView move, MoveView oppMove) { 
        if ( move.getPriority() > oppMove.getPriority() ) {
            return 1.0;  
        } else if ( move.getPriority() < oppMove.getPriority() ) {
            return 0.0;  
        } else {      
            double speed = (double) this.pokemonView1.getCurrentStat(Stat.SPD);  
            double oppSpeed = (double) this.pokemonView2.getCurrentStat(Stat.SPD); 

            if (this.pokemonView1.getNonVolatileStatus() == NonVolatileStatus.PARALYSIS ) {
                speed = speed * 0.75; 
            } 
            if (this.pokemonView2.getNonVolatileStatus() == NonVolatileStatus.PARALYSIS) {
                oppSpeed = oppSpeed * 0.75; 
            } 

            if (speed > oppSpeed) {
                return 1.0; 
            } else if (speed < oppSpeed) {
                return 0.0; 
            } else {
                return 0.5;  
            } 
        } 
    } 

    public List<Map<MoveView, List<MoveView>>> subtrees() { 
        List<MoveView> moves1 = this.pokemonView1.getAvailableMoves(); 
        List<MoveView> moves2 = this.pokemonView2.getAvailableMoves(); 

        Map<MoveView, List<MoveView>> combinations1 = new HashMap<>(); 
        Map<MoveView, List<MoveView>> combinations2 = new HashMap<>(); 
        List<Map<MoveView, List<MoveView>>> result = new ArrayList<>(); 

        for (MoveView move1: moves1) { 
            for (MoveView move2: moves2) {
                double priority = this.priority(move1, move2); 
                if ( priority == 1.0 ) { 
                    if (combinations1.containsKey(move1)) {         
                        List<MoveView> opponentMove = combinations1.get(move1); 
                        opponentMove.add(move2); 
                        combinations1.put(move1, opponentMove);   
                    } else {         
                        List<MoveView> opponentMove = new ArrayList<>(); 
                        opponentMove.add(move2); 
                        combinations1.put(move1, opponentMove);                  
                    } 
                } 

                else if ( priority == 0.0 ) { 
                    if (combinations2.containsKey(move2)) {         
                        List<MoveView> opponentMove = combinations1.get(move2); 
                        opponentMove.add(move1); 
                        combinations2.put(move2, opponentMove);   
                    } else {         
                        List<MoveView> opponentMove = new ArrayList<>(); 
                        opponentMove.add(move1); 
                        combinations2.put(move2, opponentMove);                  
                    } 
                } 
                
                else { 
                    if (combinations1.containsKey(move1)) {         
                        List<MoveView> opponentMove = combinations1.get(move1); 
                        opponentMove.add(move2); 
                        combinations1.put(move1, opponentMove);   
                    } else {         
                        List<MoveView> opponentMove = new ArrayList<>(); 
                        opponentMove.add(move2); 
                        combinations1.put(move1, opponentMove);                  
                    } 

                    if (combinations2.containsKey(move2)) {         
                        List<MoveView> opponentMove = combinations1.get(move2); 
                        opponentMove.add(move1); 
                        combinations2.put(move2, opponentMove);   
                    } else {         
                        List<MoveView> opponentMove = new ArrayList<>(); 
                        opponentMove.add(move1); 
                        combinations2.put(move2, opponentMove);                  
                    } 
                } 
            } 
        } 

        

        result.add(combinations1); 
        result.add(combinations2); 
        return result; 

    } 
} 




public class EndOfTurn {  
    BattleView battleview; 
    TeamView ourTeam; 
    TeamView oppTeam; 
    PokemonView Maxpokemonview; 
    PokemonView Minpokemonview; 

    public EndOfTurn(BattleView battleview, int ourTeamIdx) { 
        this.battleview = battleview; 
        this.ourTeam = battleview.getTeamView(ourTeamIdx); 
        this.oppTeam = battleview.getTeamView(1 - ourTeamIdx); 
        this.Maxpokemonview = this.ourTeam.getActivePokemonView(); 
        this.Minpokemonview = this.oppTeam.getActivePokemonView(); 
    } 

    public double utility() { 
        NonVolatileStatus status1 = this.Maxpokemonview.getNonVolatileStatus(); 
        NonVolatileStatus status2 = this.Minpokemonview.getNonVolatileStatus(); 

        double resultHP1 = (double) this.Maxpokemonview.getCurrentStat(Stat.HP); 
        double resultHP2 = (double) this.Minpokemonview.getCurrentStat(Stat.HP); 

        int N = new Battle(this.battleview).getTurnNumber(); 

        // team1 
        // if SEEDED 
        if (this.Maxpokemonview.getFlag(Flag.SEEDED)) { 
            resultHP1 = resultHP1 - 0.125 * 196.0; 
        }    
        // if POISONED 
        if (status1 == NonVolatileStatus.POISON) { 
            resultHP1 = resultHP1 - 0.125 * 196.0; 
        }    
        // if TOXICED 
        if (status1 == NonVolatileStatus.TOXIC) { 
            resultHP1 = resultHP1 - (N / 16) * 196.0;      
            resultHP2 = resultHP2 + (N / 16) * 196.0; 
        }   
        // if BURNED 
        if (status1 == NonVolatileStatus.BURN) { 
            resultHP1 = resultHP1 - 0.125 * 196.0; 
        }   
        // if TRAPPED 
        if (this.Maxpokemonview.getFlag(Flag.TRAPPED)) { 
            resultHP1 = resultHP1 - 0.0625 * 196.0; 
        }    

        // team2 
        // if SEEDED 
        if (this.Minpokemonview.getFlag(Flag.SEEDED)) { 
            resultHP2 = resultHP2 - 0.125 * 196.0; 
        }    
        // if POISONED 
        if (status2 == NonVolatileStatus.POISON) { 
            resultHP2 = resultHP2 - 0.125 * 196.0; 
        }    
        // if TOXICED 
        if (status2 == NonVolatileStatus.TOXIC) { 
            resultHP2 = resultHP2 - (N / 16) * 196.0;      
            resultHP1 = resultHP1 + (N / 16) * 196.0; 
        }   
        // if BURNED 
        if (status2 == NonVolatileStatus.BURN) { 
            resultHP2 = resultHP2 - 0.125 * 196.0; 
        }   
        // if TRAPPED 
        if (this.Minpokemonview.getFlag(Flag.TRAPPED)) { 
            resultHP2 = resultHP2 - 0.0625 * 196.0; 
        }    

        return resultHP1 - resultHP2; 
    }    
} 




public class MinGoSecond {  
    List<MoveView> moves; 
    BattleView battleview; 
    TeamView team; 
    TeamView opp; 
    int ourTeamIdx; 

    public MinGoSecond(List<MoveView> moves, BattleView battleview, int ourTeamIdx) {
        this.moves = moves; 
        this.battleview = battleview; 
        this.team = battleview.getTeamView(1 - ourTeamIdx); 
        this.opp = battleview.getTeamView(ourTeamIdx); 
        this.ourTeamIdx = ourTeamIdx; 
    } 

    public double utility() { 
        if ( team.getActivePokemonView().hasFainted() ) { 
            EndOfTurn ETC = new EndOfTurn(this.battleview, this.ourTeamIdx); 
            return ETC.utility(); 
        } 
        List<Double> rcUtilities = new ArrayList<>(); 
        for (MoveView move : this.moves) { 
            Resolution RC = new Resolution(this.battleview, this.team, this.opp, move); 
            List<Pair<Double,BattleView>> futureBattleview = RC.getBattleViews(); 
            double utility = 0; 
            for (Pair<Double,BattleView> futureView: futureBattleview) {
                EndOfTurn ETC = new EndOfTurn(futureView.getSecond(), this.ourTeamIdx); 
                utility = utility + futureView.getFirst() * ETC.utility(); 
            }  
            rcUtilities.add(utility); 
        } 
        double min = Collections.min(rcUtilities); 
        return min; 
    }     
} 


public class MaxGoSecond {  
    List<MoveView> moves; 
    BattleView battleview; 
    TeamView team; 
    TeamView opp; 
    int ourTeamIdx; 

    public MaxGoSecond(List<MoveView> moves, BattleView battleview, int ourTeamIdx) { 
        this.moves = moves; 
        this.battleview = battleview; 
        this.team = battleview.getTeamView(ourTeamIdx); 
        this.opp = battleview.getTeamView(1 - ourTeamIdx); 
        this.ourTeamIdx = ourTeamIdx; 
    } 

    public Pair<Double, MoveView> utility() { 
        if ( team.getActivePokemonView().hasFainted() ) { 
            EndOfTurn ETC = new EndOfTurn(this.battleview, this.ourTeamIdx); 
            return new Pair<>(ETC.utility(), null); 
        } 
        MoveView bestMove = null; 
        double maxRcUtilities = Double.MIN_VALUE; 
        for (MoveView move : this.moves) { 
            Resolution RC = new Resolution(this.battleview, this.team, this.opp, move); 
            List<Pair<Double,BattleView>> futureBattleview = RC.getBattleViews(); 
            double utility = 0; 
            for (Pair<Double,BattleView> futureView: futureBattleview) {
                EndOfTurn ETC = new EndOfTurn(futureView.getSecond(), this.ourTeamIdx); 
                utility = utility + futureView.getFirst() * ETC.utility(); 
            }  
            if (utility > maxRcUtilities) { 
                maxRcUtilities = utility; 
                bestMove = move; 
            } 
        } 
        return new Pair<>(maxRcUtilities, bestMove); 
    }     
} 




public class Resolution {     
    private BattleView battleview; 
    private TeamView team; 
    private TeamView opp; 
    private PokemonView teamPokemon;
    private PokemonView oppPokemon;
    private int teamIdx; 
    private int oppIdx; 
    private MoveView move; 
    private NonVolatileStatus status; 

    
    // Constructor that takes two PokemonView objects
    public Resolution(BattleView battleview, TeamView team, TeamView opp, MoveView move) { 
        this.battleview = battleview; 
        this.team = team; 
        this.opp = opp; 
        this.teamPokemon = team.getActivePokemonView(); 
        this.oppPokemon = opp.getActivePokemonView(); 
        this.teamIdx = team.getBattleIdx();
        this.oppIdx = opp.getBattleIdx(); 
        this.move = move; 
        this.status = teamPokemon.getNonVolatileStatus(); 
    }

    private List<Pair<Double, BattleView>> adjustedProbabilities(List<Pair<Double, BattleView>> potentialEffects, Double weight) { 
    // Adjust the probabilities of the original effects 
        List<Pair<Double, BattleView>> adjustedEffects = new ArrayList<>(); 
        for (Pair<Double, BattleView> effect : potentialEffects) {
                adjustedEffects.add(new Pair<>(effect.getFirst() * weight, effect.getSecond()));
        }
        return adjustedEffects; 
    } 
    
    public List<Pair<Double, BattleView>> getBattleViews() { 
        List<Pair<Double, BattleView>> results = new ArrayList<>(); 
        List<Pair<Double, BattleView>> moveResults = new ArrayList<>(); 
        List<Pair<Double, BattleView>> unweighted = this.move.getPotentialEffects(this.battleview, this.teamIdx, this.oppIdx); 
        if (this.teamPokemon.getFlag(Flag.CONFUSED)) { 
            moveResults.addAll(this.adjustedProbabilities(unweighted, 0.5)); 
            List<Pair<Double, BattleView>> unweightedConfused = this.move.getPotentialEffects(this.battleview, this.teamIdx, this.teamIdx); 
            moveResults.addAll(this.adjustedProbabilities(unweightedConfused, 0.5)); 
        } 
        else {
            moveResults.addAll(unweighted); 
        }  

        if ( this.status == NonVolatileStatus.PARALYSIS ) {
            results.addAll(this.adjustedProbabilities(moveResults, 0.75));  
            results.add(new Pair<>(0.25, this.battleview)); 
        } else if ( this.status == NonVolatileStatus.FREEZE ) { 
            results.addAll(this.adjustedProbabilities(moveResults, 0.098));  
            results.add(new Pair<>(0.902, this.battleview)); 
        } else { return moveResults; } 
        
        return results; 
    } 

} 
