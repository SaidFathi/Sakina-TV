package com.gathin.tvhome;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Paths;
import static org.junit.Assert.*;
import org.junit.Test;

public class FamilyGuideTest {
    @Test public void distinguishesMissingFromNone()throws Exception{
        ByteBuffer data=ByteBuffer.wrap(Files.readAllBytes(Paths.get("src/main/assets/parents-guide.bin")));
        assertEquals(4,FamilyGuide.rating(data,"tt0114709"));
        assertEquals(5,FamilyGuide.rating(data,"tt1270797"));
        assertEquals("غير متاح",FamilyGuide.label(FamilyGuide.rating(data,"tt0000000")));
        assertEquals("لا يوجد",FamilyGuide.label(4));
        assertEquals("شديد",FamilyGuide.label(3));
        assertNotEquals(FamilyGuide.edition(0),FamilyGuide.edition(4));
        int prev=-1;
        while(data.hasRemaining()){
            int id=data.getInt()>>>3;
            assertTrue(id>prev);prev=id;
        }
    }
    @Test public void useWorkLinkAndHtmlPlotOnly(){
        assertEquals("tt4530832",FamilyGuide.imdb("<a href=\"https://www.imdb.com/title/tt4530832\">"));
        assertEquals("",FamilyGuide.imdb("trailer tt1234567"));
        assertEquals("بداية الرحلة",FamilyGuide.plot("<strong>ملخص القصة:</strong>\n<p><p>بداية <b>الرحلة</b></p></p>"));
        assertEquals("أول آخر",FamilyGuide.plot("<strong>ملخص القصة:</strong><p>أول<a id='read-more'>...اقرأ المزيد</a><span>آخر</span></p>"));
        assertEquals("",FamilyGuide.plot("فيلم مشاهدة أونلاين"));
        assertEquals("one two…",FamilyGuide.brief("one two three",9));
    }
}
