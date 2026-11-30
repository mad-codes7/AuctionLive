package com.auctionlive.auction;
import java.util.*;
public final class AuctionRules {
 private AuctionRules(){}
 public enum Mode {ENGLISH,IPL,DUTCH,REVERSE,SEALED,VICKREY,SILENT,MULTI_UNIT}
 public record Offer(UUID bidder,long amount,long sequence){}
 public record Winner(UUID bidder,long price){}
 public static List<Winner> determine(Mode mode,List<Offer> offers,long reserve,int quantity){
 if(reserve<0||quantity<1)throw new IllegalArgumentException("Invalid rules");
 var latest=new HashMap<UUID,Offer>();
 for(var o:offers){if(o.amount()<=0)throw new IllegalArgumentException("Invalid offer");latest.merge(o.bidder(),o,(a,b)->a.sequence()>b.sequence()?a:b);}
 var ranked=new ArrayList<>(latest.values());
 if(mode==Mode.REVERSE){
 ranked.removeIf(o->reserve>0&&o.amount()>reserve);
 ranked.sort(Comparator.comparingLong(Offer::amount).thenComparingLong(Offer::sequence));
 }else{
 ranked.removeIf(o->o.amount()<reserve);
 ranked.sort(Comparator.comparingLong(Offer::amount).reversed().thenComparingLong(Offer::sequence));
 }
 if(ranked.isEmpty())return List.of();
 if(mode==Mode.DUTCH){var first=ranked.stream().min(Comparator.comparingLong(Offer::sequence)).orElseThrow();return List.of(new Winner(first.bidder(),first.amount()));}
 if(mode==Mode.MULTI_UNIT)return ranked.stream().limit(quantity).map(o->new Winner(o.bidder(),o.amount())).toList();
 var first=ranked.getFirst();
 long price=mode==Mode.VICKREY?Math.max(reserve,ranked.size()>1?ranked.get(1).amount():0):first.amount();
 return List.of(new Winner(first.bidder(),price));
 }
 public static long dutchAsk(long base,long floor,long decrement,long elapsedSteps){
 if(base<floor||floor<0||decrement<=0||elapsedSteps<0)throw new IllegalArgumentException("Invalid Dutch parameters");
 long distance=base-floor;
 if(elapsedSteps>distance/decrement)return floor;
 return base-elapsedSteps*decrement;
 }
}
