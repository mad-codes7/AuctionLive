package com.auctionlive.auction;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.auctionlive.auction.AuctionRules.*;
class AuctionRulesTest {
 final UUID a=UUID.randomUUID(),b=UUID.randomUUID(),c=UUID.randomUUID();
 @Test void ascendingTie(){assertEquals(List.of(new Winner(a,200)),determine(Mode.ENGLISH,List.of(new Offer(b,200,2),new Offer(a,200,1)),100,1));}
 @Test void reserve(){assertTrue(determine(Mode.SILENT,List.of(new Offer(a,99,1)),100,1).isEmpty());}
 @Test void sealedReplacement(){assertEquals(List.of(new Winner(b,150)),determine(Mode.SEALED,List.of(new Offer(a,200,1),new Offer(a,120,3),new Offer(b,150,2)),100,1));}
 @Test void secondPrice(){assertEquals(List.of(new Winner(a,150)),determine(Mode.VICKREY,List.of(new Offer(a,200,1),new Offer(b,150,2)),100,1));}
 @Test void soleVickrey(){assertEquals(List.of(new Winner(a,100)),determine(Mode.VICKREY,List.of(new Offer(a,200,1)),100,1));}
 @Test void reverse(){assertEquals(List.of(new Winner(b,90)),determine(Mode.REVERSE,List.of(new Offer(a,100,1),new Offer(b,90,2)),120,1));}
 @Test void multiUnit(){assertEquals(List.of(new Winner(a,200),new Winner(b,150)),determine(Mode.MULTI_UNIT,List.of(new Offer(a,200,1),new Offer(b,150,2),new Offer(c,110,3)),100,2));}
 @Test void dutch(){assertEquals(100,dutchAsk(200,100,30,4));assertEquals(170,dutchAsk(200,100,30,1));assertEquals(List.of(new Winner(a,170)),determine(Mode.DUTCH,List.of(new Offer(a,170,1),new Offer(b,180,2)),100,1));}
}
