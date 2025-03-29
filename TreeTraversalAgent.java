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


public class TreeTraversalAgent
    extends Agent
{

	private class StochasticTreeSearcher
        extends Object
        implements Callable<Pair<MoveView, Long> >  // so this object can be run in a background thread
	{

        // TODO: feel free to add any fields here! If you do, you should probably modify the constructor
        // of this class and add some getters for them. If the fields you add aren't final you should add setters too!
		private final BattleView rootView;
        private final int maxDepth;
        private final int myTeamIdx;

        // If you change the parameters of the constructor, you will also have to change
        // the getMove(...) method of TreeTraversalAgent!
		public StochasticTreeSearcher(BattleView rootView, int maxDepth, int myTeamIdx)
        {
            this.rootView = rootView;
            this.maxDepth = maxDepth;
            this.myTeamIdx = myTeamIdx;
        }

        // Getter methods. Since the default fields are declared final, we don't need setters
        // but if you make any fields that aren't final you should give them setters!
		public BattleView getRootView() { return this.rootView; }
        public int getMaxDepth() { return this.maxDepth; }
        public int getMyTeamIdx() { return this.myTeamIdx; }

		/**
		 * TODO: implement me!
		 * This method should perform your tree-search from the root of the entire tree.
         * You are welcome to add any extra parameters that you want! If you do, you will also have to change
         * The call method in this class!
		 * @param node the node to perform the search on (i.e. the root of the entire tree)
		 * @return The MoveView that your agent should execute
		 */
        public MoveView stochasticTreeSearch(BattleView rootView) //, int depth)
        {   
            if (rootView == null) {
                System.out.println("root node null"); 
                return null;
            } 

            MoveOrder MO = new MoveOrder(rootView.getTeam1View(), rootView.getTeam2View()); 
            List<Map<MoveView, List<MoveView>>> buckets = MO.subtrees(); 
            Map<MoveView, List<MoveView>> combinations1 = buckets.get(0); 
            Map<MoveView, List<MoveView>> combinations2 = buckets.get(1); 
            PokemonView ourPokemon = rootView.getTeamView(this.myTeamIdx).getActivePokemonView(); 
            PokemonView oppPokemon = rootView.getTeamView(1 - this.myTeamIdx).getActivePokemonView(); 

            double originalHP1 = (double) ourPokemon.getCurrentStat(Stat.HP); 
            double originalHP2 = (double) oppPokemon.getCurrentStat(Stat.HP); 


             
            // Max Go First: 
              
            double maxUtility = -1 * Double.MAX_VALUE; 
            MoveView bestMove1 = null; 
            for (MoveView move : combinations1.keySet()) {  
                System.out.println("selected move 1");
                System.out.println(move.getName());
                Resolution RC = new Resolution(rootView, rootView.getTeam1View(), rootView.getTeam2View(), move); 
                List<Pair<Double,BattleView>> futureBattleview = RC.getBattleViews(); 
                double rcUtility = 0; 
                for (Pair<Double,BattleView> futureView: futureBattleview) { 
                    MinGoSecond child = new MinGoSecond(combinations1.get(move), futureView.getSecond(), this.myTeamIdx, originalHP1, originalHP2); 
                    rcUtility = rcUtility + futureView.getFirst() * child.utility(); 
                }  
                System.out.println("RCU: " + rcUtility); 
                System.out.println("MAXU: " + maxUtility); 
                System.out.println(rcUtility > maxUtility); 
                if (rcUtility > maxUtility) { 
                    bestMove1 = move; 
                    maxUtility = rcUtility; 
                } 
            } 
            System.out.println("done move1");
            // System.out.println(bestMove1 == null);
            // System.out.println(combinations1.isEmpty());
            


            // Min Go First: 
            double minUtility = Double.MAX_VALUE; 
            MoveView bestMove2 = null; 
            double rcUtility = 0; 
            for (MoveView move : combinations2.keySet()) { 
                System.out.println("selected move 2");
                Resolution RC = new Resolution(rootView, rootView.getTeam2View(), rootView.getTeam1View(), move); 
                List<Pair<Double,BattleView>> futureBattleview = RC.getBattleViews(); 
                // double rcUtility = 0; 
                MoveView bestChildMove = null; 
                for (Pair<Double,BattleView> futureView: futureBattleview) { 
                    MaxGoSecond child = new MaxGoSecond(combinations2.get(move), futureView.getSecond(), this.myTeamIdx,originalHP1, originalHP2); 
                    Pair<Double, MoveView> childResult = child.utility(); 
                    bestChildMove = childResult.getSecond(); 
                    rcUtility = rcUtility + futureView.getFirst() * childResult.getFirst(); 
                }  
                if (rcUtility < minUtility) { 
                    minUtility = rcUtility; 
                    bestMove2 = bestChildMove; 
                } 
            }  
            System.out.println("done move2"); 
            // System.out.println(bestMove2 == null);
            // System.out.println(combinations2.isEmpty());



            if (!(combinations1.keySet().isEmpty() && combinations2.keySet().isEmpty())) {
            if (combinations1.keySet().isEmpty()) {
                // if (bestMove2 == null) {System.out.println("BestMove2 is null " + rcUtility + " MIN " + minUtility); } 
                // else {System.out.println(bestMove2.getName());} 
                return bestMove2; 
            } 
            if (combinations2.keySet().isEmpty()) {
                // System.out.println(bestMove1.getName());
                return bestMove1; 
            } 
            if (maxUtility >= minUtility) {
                // System.out.println(bestMove1.getName());
                return bestMove1; 
            } else {
                // System.out.println(bestMove2.getName());
                return bestMove2; 
            } 
            } 
            System.out.println("BOTH ARE EMPTY"); 
            return null; 
        } 

        

        @Override
        public Pair<MoveView, Long> call() throws Exception
        {
            double startTime = System.nanoTime();

            MoveView move = this.stochasticTreeSearch(this.getRootView());
            double endTime = System.nanoTime();

            return new Pair<MoveView, Long>(move, (long)((endTime-startTime)/1000000));
        }
		
	}

	private final int maxDepth;
    private long maxThinkingTimePerMoveInMS;

	public TreeTraversalAgent()
    {
        super();
        this.maxThinkingTimePerMoveInMS = 180000 * 2; // 6 min/move
        this.maxDepth = 1000; // set this however you want
    }

    /**
     * Some constants
     */
    public int getMaxDepth() { return this.maxDepth; }
    public long getMaxThinkingTimePerMoveInMS() { return this.maxThinkingTimePerMoveInMS; }

    @Override
    public Integer chooseNextPokemon (BattleView view)
    {
        // TODO: replace me! This code calculates the first-available pokemon.
        // It is likely a good idea to expand a bunch of trees with different choices as the active pokemon on your
        // team, and see which pokemon is your best choice by comparing the values of the root nodes.

        int FastestPokemon = 0; 
        double FastestSpeed = 0; 
        for(int idx = 0; idx < this.getMyTeamView(view).size(); ++idx)
        {   
            PokemonView availablePokemon = this.getMyTeamView(view).getPokemonView(idx);

            if(!availablePokemon.hasFainted())
            {   
                double speed = (double) availablePokemon.getCurrentStat(Stat.SPD);  
                if (availablePokemon.getNonVolatileStatus() == NonVolatileStatus.PARALYSIS ) {
                    speed = speed * 0.75; 
                } 
                if (speed > FastestSpeed) { 
                    FastestSpeed = speed; 
                    FastestPokemon = idx; }  
            }
        }
        return FastestPokemon; 

        
    }

    /**
     * This method is responsible for getting a move selected via the minimax algorithm.
     * There is some setup for this to work, namely making sure the agent doesn't run out of time.
     * Please do not modify.
     */
    @Override
    public MoveView getMove(BattleView battleView)
    {

        // will run the minimax algorithm in a background thread with a timeout
        ExecutorService backgroundThreadManager = Executors.newSingleThreadExecutor();

        // preallocate so we don't spend precious time doing it when we are recording duration
        MoveView move = null;
        long durationInMs = 0;

        // this obj will run in the background
        StochasticTreeSearcher searcherObject = new StochasticTreeSearcher(
            battleView,
            this.getMaxDepth(),
            this.getMyTeamIdx()
        );

        // submit the job
        Future<Pair<MoveView, Long> > future = backgroundThreadManager.submit(searcherObject);

        try
        {
            // set the timeout
            Pair<MoveView, Long> moveAndDuration = future.get(
                this.getMaxThinkingTimePerMoveInMS(),
                TimeUnit.MILLISECONDS
            );

            // if we get here the move was chosen quick enough! :)
            move = moveAndDuration.getFirst();
            durationInMs = moveAndDuration.getSecond();

            // convert the move into a text form (algebraic notation) and stream it somewhere
            // Streamer.getStreamer(this.getFilePath()).streamMove(move, Planner.getPlanner().getGame());
        } catch(TimeoutException e)
        {
            // timeout = out of time...you lose!
            System.err.println("Timeout!");
            System.err.println("Team [" + (this.getMyTeamIdx()+1) + " loses!");
            System.exit(-1);
        } catch(InterruptedException e)
        {
            e.printStackTrace();
            System.exit(-1);
        } catch(ExecutionException e)
        {
            e.printStackTrace();
            System.exit(-1);
        }

        return move;
    }



















    



///// Node Classes 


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
        System.out.println(pokemonView1.getName() + " Pokemon 2: " + pokemonView2.getName()); 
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
        MoveView activeMove1 = pokemonView1.getActiveMoveView(); 
        MoveView activeMove2 = pokemonView2.getActiveMoveView(); 

        List<MoveView> moves1 = new ArrayList<>(); 
        List<MoveView> moves2 = new ArrayList<>(); 

        if ((activeMove1 != null) &&  (activeMove1.getName().equals("Light Screen") || activeMove1.getName().equals("Pin Missile") || activeMove1.getName().equals("Double-Slap") || activeMove1.getName().equals("Twinneedle"))) { 
            moves1.add(activeMove1); 
        } 
        if ((activeMove2 != null) &&  (activeMove2.getName().equals("Light Screen") || activeMove2.getName().equals("Pin Missile") || activeMove2.getName().equals("Double-Slap") || activeMove2.getName().equals("Twinneedle"))) { 
            moves2.add(activeMove2); 
        }



  
        else { 
        moves1 = this.pokemonView1.getAvailableMoves(); 
        moves2 = this.pokemonView2.getAvailableMoves(); } 
        for (MoveView move : moves1) {
            System.out.println("OurTeam Move: " + move.getName() + " | Power: " + move.getPower());
        }

        for (MoveView move : moves1) {
            System.out.println("OppTeam Move: " + move.getName() + " | Power: " + move.getPower());
        }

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
                        List<MoveView> opponentMove = combinations2.get(move2); 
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
                        List<MoveView> opponentMove = combinations2.get(move2); 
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
    int ourTeamIdx; 

    public EndOfTurn(BattleView battleview, int ourTeamIdx) { 
        this.battleview = battleview; 
        this.ourTeam = battleview.getTeamView(ourTeamIdx); 
        this.oppTeam = battleview.getTeamView(1 - ourTeamIdx); 
        this.Maxpokemonview = this.ourTeam.getActivePokemonView(); 
        this.Minpokemonview = this.oppTeam.getActivePokemonView(); 
        this.ourTeamIdx = ourTeamIdx; 
    } 

    public double utility(double previousHP1, double previousHP2) { 
        NonVolatileStatus status1 = this.Maxpokemonview.getNonVolatileStatus(); 
        NonVolatileStatus status2 = this.Minpokemonview.getNonVolatileStatus(); 

        double originalHP1 = (double) this.Maxpokemonview.getInitialStat(Stat.HP); 
        double originalHP2 = (double) this.Minpokemonview.getInitialStat(Stat.HP); 
    
        double resultHP1 = (double) this.Maxpokemonview.getCurrentStat(Stat.HP); 
        double resultHP2 = (double) this.Minpokemonview.getCurrentStat(Stat.HP); 

        int N = new Battle(this.battleview).getTurnNumber(); 

        List<BattleView> newBattleviews = this.battleview.applyPostTurnConditions(); 
        double average = 0; 
        double count = 0; 
            // double resultHP1 = (double) future.getTeamView(this.ourTeamIdx).getActivePokemonView().getCurrentStat(Stat.HP); 
            // double resultHP2 = (double) future.getTeamView(1 - this.ourTeamIdx).getActivePokemonView().getCurrentStat(Stat.HP); 
            // double faintedCredit = 0; 
            // if (future.getTeamView(this.ourTeamIdx).getActivePokemonView().hasFainted()) {
            //     faintedCredit = -70; 
            // } 
            // if (future.getTeamView(1 - this.ourTeamIdx).getActivePokemonView().hasFainted()) {
            //     faintedCredit = 170; 
            // } 

             // team1 
        // if SEEDED 
        if (this.Maxpokemonview.getFlag(Flag.SEEDED)) { 
            resultHP1 = resultHP1 - 0.125 * originalHP1; 
            resultHP2 = resultHP2 + 0.125 * originalHP1; 
        }    
        // if POISONED 
        if (status1 == NonVolatileStatus.POISON) { 
            resultHP1 = resultHP1 - 0.125 * originalHP1; 
        }    
        // if TOXICED 
        if (status1 == NonVolatileStatus.TOXIC) { 
            resultHP1 = resultHP1 - (N / 16) * originalHP1;      
        }   
        // if BURNED 
        if (status1 == NonVolatileStatus.BURN) { 
            resultHP1 = resultHP1 - 0.125 * originalHP1; 
        }   
        // if TRAPPED 
        if (this.Maxpokemonview.getFlag(Flag.TRAPPED)) { 
            resultHP1 = resultHP1 - 0.0625 * originalHP1; 
        }    

        // team2 
        // if SEEDED 
        if (this.Minpokemonview.getFlag(Flag.SEEDED)) { 
            resultHP2 = resultHP2 - 0.125 * originalHP2; 
            resultHP1 = resultHP2 + 0.125 * originalHP2; 
            
        }    
        // if POISONED 
        if (status2 == NonVolatileStatus.POISON) { 
            resultHP2 = resultHP2 - 0.125 * originalHP2; 
        }    
        // if TOXICED 
        if (status2 == NonVolatileStatus.TOXIC) { 
            resultHP2 = resultHP2 - (N / 16) * originalHP2;      
        }   
        // if BURNED 
        if (status2 == NonVolatileStatus.BURN) { 
            resultHP2 = resultHP2 - 0.125 * originalHP2; 
        }   
        // if TRAPPED 
        if (this.Minpokemonview.getFlag(Flag.TRAPPED)) { 
            resultHP2 = resultHP2 - 0.0625 * originalHP2; 
        }    


            average = average + (previousHP2 - resultHP2) - (previousHP1 - resultHP1);  
         

        return average; 
    }    
} 




public class MinGoSecond {  
    List<MoveView> moves; 
    BattleView battleview; 
    TeamView team; 
    TeamView opp; 
    int ourTeamIdx; 
    double previousHP1; 
    double previousHP2; 

    public MinGoSecond(List<MoveView> moves, BattleView battleview, int ourTeamIdx, double previousHP1, double previousHP2) {
        this.moves = moves; 
        this.battleview = battleview; 
        this.team = battleview.getTeamView(1 - ourTeamIdx); 
        this.opp = battleview.getTeamView(ourTeamIdx); 
        this.ourTeamIdx = ourTeamIdx; 
        this.previousHP1 = previousHP1; 
        this.previousHP2 = previousHP2; 
    } 

    public double utility() { 
        // System.out.println("fainted? : " + team.getActivePokemonView().hasFainted()); 
        // if ( team.getActivePokemonView().hasFainted() ) { 
        //     EndOfTurn ETC = new EndOfTurn(this.battleview, this.ourTeamIdx); 
        //     System.out.println(ETC.utility(this.previousHP1, this.previousHP2)); 
        //     return ETC.utility(this.previousHP1, this.previousHP2); 
        // } 
        List<Double> rcUtilities = new ArrayList<>(); 
        for (MoveView move : this.moves) { 
            Resolution RC = new Resolution(this.battleview, this.team, this.opp, move); 
            List<Pair<Double,BattleView>> futureBattleview = RC.getBattleViews(); 

            double utility = 0; 
            for (Pair<Double,BattleView> futureView: futureBattleview) {
                EndOfTurn ETC = new EndOfTurn(futureView.getSecond(), this.ourTeamIdx); 
                utility = utility + futureView.getFirst() * ETC.utility(this.previousHP1, this.previousHP2); 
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
    double previousHP1; 
    double previousHP2; 

    public MaxGoSecond(List<MoveView> moves, BattleView battleview, int ourTeamIdx, double previousHP1, double previousHP2) { 
        this.moves = moves; 
        this.battleview = battleview; 
        this.team = battleview.getTeamView(ourTeamIdx); 
        this.opp = battleview.getTeamView(1 - ourTeamIdx); 
        this.ourTeamIdx = ourTeamIdx; 
    } 

    public Pair<Double, MoveView> utility() { 
        if ( team.getActivePokemonView().hasFainted() ) { 
             EndOfTurn ETC = new EndOfTurn(this.battleview, this.ourTeamIdx); 
             return new Pair<>(ETC.utility(this.previousHP1, this.previousHP2), null); 
        } 
        MoveView bestMove = null; 
        double maxRcUtilities = Double.MIN_VALUE; 
        for (MoveView move : this.moves) { 
            Resolution RC = new Resolution(this.battleview, this.team, this.opp, move); 
            List<Pair<Double,BattleView>> futureBattleview = RC.getBattleViews(); 
            double utility = 0; 
            for (Pair<Double,BattleView> futureView: futureBattleview) {
                EndOfTurn ETC = new EndOfTurn(futureView.getSecond(), this.ourTeamIdx); 
                utility = utility + futureView.getFirst() * ETC.utility(this.previousHP1, this.previousHP2); 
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






}



