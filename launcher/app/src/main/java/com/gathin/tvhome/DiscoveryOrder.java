package com.gathin.tvhome;

import java.util.*;

final class DiscoveryOrder {
    private DiscoveryOrder(){}
    static String key(String type,String title){
        String s=title.toLowerCase(Locale.ROOT).replaceAll("(?i)(,? season |: season | الموسم )\\d+.*$","")
                .replaceAll("[ً-ٟـ]","").replaceAll("[أإآ]","ا").replaceAll("[^\\p{L}\\p{N}]","");
        return (type.startsWith("فيلم")?"m":type.startsWith("برنامج")?"p":"s")+s;
    }
    // History is oldest first. Sample across providers, so a long chart cannot bury a smaller one.
    static int pick(List<String> keys,List<String> providers,Set<String> wide,List<String> history,
                    String previous,Random random,boolean preferArt){
        if(keys.isEmpty())return -1;
        List<Integer> eligible=new ArrayList<>();
        int limit=Math.min(26,keys.size()-1);
        List<String> blocked=history.subList(Math.max(0,history.size()-limit),history.size());
        for(int i=0;i<keys.size();i++)if(!blocked.contains(keys.get(i)))eligible.add(i);
        if(eligible.isEmpty())return 0;
        // Prefer fresh broadcasts without letting them monopolize the home banner.
        boolean priority=eligible.stream().anyMatch(i->providers.get(i).equals("topTV"));
        boolean foreign=eligible.stream().anyMatch(i->providers.get(i).equals("foreignTV"));
        boolean initial=previous.isEmpty();
        if(priority && (initial||(!previous.equals("topTV")&&random.nextInt(100)<45))){
            eligible.removeIf(i->!providers.get(i).equals("topTV"));
        }else if(foreign && (initial||(!previous.equals("foreignTV")&&random.nextInt(100)<45))){
            eligible.removeIf(i->!providers.get(i).equals("foreignTV"));
        }else{
            if(!preferArt && eligible.stream().anyMatch(i->!history.contains(keys.get(i))))
                eligible.removeIf(i->history.contains(keys.get(i)));
            if(preferArt && eligible.stream().anyMatch(i->wide.contains(keys.get(i))))
                eligible.removeIf(i->!wide.contains(keys.get(i)));
            if(eligible.stream().anyMatch(i->!providers.get(i).equals(previous)))
                eligible.removeIf(i->providers.get(i).equals(previous));
        }
        if(eligible.stream().allMatch(i->providers.get(i).equals("topTV"))){
            // Schedule order within the next group of high-priority showings.
            if(initial)return eligible.get(0);
            if(eligible.size()>3)eligible.subList(3,eligible.size()).clear();
        }
        List<String> sources=new ArrayList<>();
        for(int i:eligible)if(!sources.contains(providers.get(i)))sources.add(providers.get(i));
        String choice=sources.get(random.nextInt(sources.size()));
        eligible.removeIf(i->!choice.equals(providers.get(i)));
        Collections.shuffle(eligible,random);
        eligible.sort(Comparator.comparingInt(i->history.indexOf(keys.get(i))));
        return eligible.get(0);
    }
}