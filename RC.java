public class RC {
    // Assuming NonVolatileStatus is an enum defined elsewhere
    public enum NonVolatileStatus {
        NONE, PARALYSIS, POISON, BURN, FREEZE, SLEEP
    }
    
    private PokemonView pokemonView1;
    private PokemonView pokemonView2;
    private NonVolatileStatus status1;
    private NonVolatileStatus status2;
    
    // Constructor that takes two PokemonView objects
    public RC(PokemonView pokemonView1, PokemonView pokemonView2) {
        this.pokemonView1 = pokemonView1;
        this.pokemonView2 = pokemonView2;
        this.status1 = this.pokemonView1.getNonVolatileStatus();
        this.status2 = this.pokemonView2.getNonVolatileStatus();
    }
    
    // Method to handle paralysis effect
    public Pair<Double, BattleView> handleParalysis(BattleView battleView, int teamIdx, int pokemonIdx) {
        TeamView team = battleView.getTeamView(teamIdx);
        PokemonView pokemon = team.getPokemonView(pokemonIdx);
        
        // Check if the Pokemon is paralyzed
        if (pokemon.getNonVolatileStatus() == NonVolatileStatus.PARALYSIS) {
            // There's a 25% chance the Pokemon won't move due to paralysis
            return new Pair<>(0.25, battleView);
        }
        
        // If not paralyzed, return 0.0 probability (won't be affected)
        return new Pair<>(0.0, battleView);
    }
    
    // Method to handle confusion effect
    public Pair<Double, BattleView> handleConfusion(BattleView battleView, int teamIdx, int pokemonIdx) {
        TeamView team = battleView.getTeamView(teamIdx);
        PokemonView pokemon = team.getPokemonView(pokemonIdx);
        
        // Check if the Pokemon is confused (assuming there's a method to check this)
        if (pokemon.isConfused()) {
            // There's a 50% chance the Pokemon will hurt itself instead of executing the selected move
            return new Pair<>(0.5, battleView);
        }
        
        // If not confused, return 0.0 probability
        return new Pair<>(0.0, battleView);
    }
    
    // Method to apply status effects to getPotentialEffects results
    public List<Pair<Double, BattleView>> applyStatusEffects(List<Pair<Double, BattleView>> potentialEffects, 
                                                            int teamIdx, int pokemonIdx) {
        List<Pair<Double, BattleView>> adjustedEffects = new ArrayList<>();
        
        // Get paralysis and confusion probabilities
        Pair<Double, BattleView> paralysisEffect = handleParalysis(potentialEffects.get(0).getSecond(), teamIdx, pokemonIdx);
        Pair<Double, BattleView> confusionEffect = handleConfusion(potentialEffects.get(0).getSecond(), teamIdx, pokemonIdx);
        
        double paraProb = paralysisEffect.getFirst();
        double confProb = confusionEffect.getFirst();
        
        // If there's a chance of paralysis, add it to the potential effects
        if (paraProb > 0) {
            adjustedEffects.add(new Pair<>(paraProb, paralysisEffect.getSecond()));
        }
        
        // If there's a chance of confusion, add it to the potential effects
        if (confProb > 0) {
            adjustedEffects.add(new Pair<>(confProb, confusionEffect.getSecond()));
        }
        
        // Adjust the probabilities of the original effects
        double remainingProb = 1.0 - paraProb - confProb;
        if (remainingProb > 0) {
            for (Pair<Double, BattleView> effect : potentialEffects) {
                adjustedEffects.add(new Pair<>(effect.getFirst() * remainingProb, effect.getSecond()));
            }
        }
        
        return adjustedEffects;
    }
}

