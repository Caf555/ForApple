package tw.weatherclock.widget;

import org.junit.Test;

/** 深字版，和 WorldTest 平行跑 */
public class WorldDarkTest extends WorldTest {
    @Override public void light() { }
    @Override public void world() { }
    @Test public void dark() throws Exception { matrix("dark"); }
}
