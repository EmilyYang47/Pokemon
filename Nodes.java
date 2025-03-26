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


// JAVA PROJECT IMPORTS


static class MoveOrder { 
    TeamView teamview1;  
    TeamView teamview2; 
    PokemonView pokemonView1; 
    PokemonView pokemonView2; 


    MoveOrder(TeamView teamview1, TeamView teamview2) {
        this.teamview1 = teamview1; 
        this.teamview2 = teamview2; 
        this.pokemonView1 = this.teamview1.getActivePokemonView(); 
        this.pokemonView2 = this.teamview2.getActivePokemonView(); 
    } 

    public double priority(MoveView move, MoveView oppMove) { 
        if ( move.getPriority() > oppMove.getPriority() ) {
            return 1.0 
        } else if ( move.getPriority() < oppMove.getPriority() ) {
            return 0.0 
        } else {      
            double speed = (double) this.pokemonView1.getCurrentStat(Stat.SPD);  
            double oppSpeed = (double) this.pokemonView2.getCurrentStat(Stat.SPD); 

            if (this.pokemonView1.getNonVolatileStatus() == NonVolatileStatus.PARALYSIS) {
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
                return 0.5 
            } 
        } 
    } 

    public List<Map<MoveView, List<MoveView>>> subtrees() { 
        List<MoveView> moves1 = this.pokemonView1.getAvailableMoves(); 
        List<MoveView> moves2 = this.pokemonView2.getAvailableMoves(); 

        Map<MoveView, List<MoveView>> combinations1 = new HashMap<>(); 
        Map<MoveView, List<MoveView>> combinations2 = new HashMap<>(); 
        List<Map<MoveView, List<MoveView>>> result = new HashMap<>(); 

        for (MoveView move1: moves1) { 
            for (MoveView move2: moves2) {
                double priority = this.priority(move1, move2); 
                if ( priority == 1.0 ) { 
                    if combinations1.contains(move1) {         
                        List<MoveView> opponentMove = combinations1.get(move1); 
                        opponentMove.add(move2); 
                        combinations1.put(move1, opponentMove);   
                    } else {         
                        List<MoveView> opponentMove = new HashMap<>(); 
                        opponentMove.add(move2); 
                        combinations1.put(move1, opponentMove);                  
                    } 
                } 

                else if ( priority == 0.0 ) { 
                    if combinations2.contains(move2) {         
                        List<MoveView> opponentMove = combinations1.get(move2); 
                        opponentMove.add(move1); 
                        combinations2.put(move2, opponentMove);   
                    } else {         
                        List<MoveView> opponentMove = new HashMap<>(); 
                        opponentMove.add(move1); 
                        combinations2.put(move2, opponentMove);                  
                    } 
                } 
                
                else { 
                    if combinations1.contains(move1) {         
                        List<MoveView> opponentMove = combinations1.get(move1); 
                        opponentMove.add(move2); 
                        combinations1.put(move1, opponentMove);   
                    } else {         
                        List<MoveView> opponentMove = new HashMap<>(); 
                        opponentMove.add(move2); 
                        combinations1.put(move1, opponentMove);                  
                    } 

                    if combinations2.contains(move2) {         
                        List<MoveView> opponentMove = combinations1.get(move2); 
                        opponentMove.add(move1); 
                        combinations2.put(move2, opponentMove);   
                    } else {         
                        List<MoveView> opponentMove = new HashMap<>(); 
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




static class EndOfTurn {  
    BattleView battleview; 
    TeamView teamview1; 
    TeamView teamview2; 
    PokemonView pokemonview1; 
    PokemonView pokemonview2; 

    MoveOrder(BattleView battleview) { 
        this.battleview = battleview; 
        this.teamview1 = battleview.getTeam1View(); 
        this.teamview2 = battleview.getTeam2View(); 
        this.pokemonview1 = this.teamview1.getActivePokemonView(); 
        this.pokemonview2 = this.teamview2.getActivePokemonView(); 

    } 


    public double result() { 
        NonVolatileStatus status1 = this.pokemonview1.getNonVolatileStatus(); 
        NonVolatileStatus status2 = this.pokemonview2.getNonVolatileStatus(); 

        double resultHP1 = (double) this.pokemonview1.getCurrentStat(Stat.HP); 
        double resultHP2 = (double) this.pokemonview2.getCurrentStat(Stat.HP); 

        int N = new Battle(this.battleView).getTurnNumber(); 


        List<BattleView> futureBattleview = new HashMap<>();  

        // dealing with HPs 
        // team1 
        // if SEEDED 
        if (this.pokemonview1.getFlag(Flag.SEEDED)) { 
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
        if (this.pokemonview1.getFlag(Flag.TRAPPED)) { 
            resultHP1 = resultHP1 - 0.0625 * 196.0; 
        }    

        // team2 
        // if SEEDED 
        if (this.pokemonview2.getFlag(Flag.SEEDED)) { 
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
        if (this.getFlag(Flag.TRAPPED)) { 
            resultHP2 = resultHP2 - 0.0625 * 196.0; 
        }    






        
        /// count down: 
        /// CFN. This will appear when a pokemon is confused. A pokemon will remain confused for anywhere 
        /// between 2 to 5 turns maximum. This is cured when the confused pokemon is swapped out or the confusion duration ends. 
        /// 
        /// TRP. This will appear when a pokemon is trapped. Trapped pokemon cannot be swapped out until the trap ends. 
        /// The duration of a trap are set by moves designed to trap pokemon (e.g. Fire Spin, etc.).
           
        /// counters for FREEZE/SLEEP 
        /// 
        /// SWAP 


    } 

  
    
} 




static class MinGoSecond {  
    PokemonView pokemonview; 
    PokemonView pokemonview1; 
    List<MoveView> moves; 
    int hp; 

    MoveOrder(PokemonView pokemonview, PokemonView pokemonview1, List<MoveView>, moves) {
        this.pokemonview = pokemonview; 
        this.pokemonview1 = pokemonview1; 
        this.moves = moves; 
        this.hp = pokemonview.getCurrentStat(Stat.HP);  

    } 

    public double utility() { 
        List<double> rcUtilities = new HashMap<>(); 
        for (MoveView move: this.moves) { 
            Resolution RC = new Resolution(move); 
            List<BattleView> futreuBattleview = RC.getBattleViews(); 
            for (BattleView futureView: futureBattleview) {
                Resolution ETC = new EndOfTurn(move); 





            }  
            
        } 
    } 

    
} 

