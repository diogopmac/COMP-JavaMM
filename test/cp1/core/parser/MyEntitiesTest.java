package cp1.core.parser;

import org.junit.Test;
import pt.up.fe.comp.test.env.JmmTestEnv;

import static pt.up.fe.comp.cp1.core.parser.RulesNames.EXPRESSION;
import static pt.up.fe.comp.cp1.core.parser.RulesNames.STATEMENT;

public class MyEntitiesTest extends JmmTestEnv {
    public MyEntitiesTest() {
        super("", "");
    }

    @Test
    public void testNewAssign() {
        parseSnippet("b = new X();", STATEMENT);
        parseSnippet("b = new X(argument1);", STATEMENT);
        parseSnippet("b = new X(argument1, argument2);", STATEMENT);
        parseSnippet("b = new X(1+3*4, 13*5*8);", STATEMENT);
    }

    @Test
    public void testNewAssignFail() {
        parseSnippetWithErrors("b = new Y(1argument);", STATEMENT);
        parseSnippetWithErrors("b = new Y(,argument1);", STATEMENT);
    }

    @Test
    public void testIncrement() {
        parseSnippet("++a", EXPRESSION);
        parseSnippet("++a;", STATEMENT);
        parseSnippet("--a", EXPRESSION);
        parseSnippet("--a;", STATEMENT);
        parseSnippet("++a + 3;", STATEMENT);
    }

    @Test
    public void testIncrementFail() {
        parseSnippetWithErrors("a++", EXPRESSION);
        parseSnippetWithErrors("++1a", EXPRESSION);
    }

    @Test
    public void testEquals() {
        parseSnippet("a == b;", STATEMENT);
        parseSnippet("a != b;", STATEMENT);
        parseSnippet("++a == ++b;", STATEMENT);
        parseSnippet("--a == --b;", STATEMENT);
        parseSnippet("a + 3 * 4 == !b;", STATEMENT);
    }

    @Test
    public void testEqualsFail() {
        parseSnippetWithErrors("1a == b;", STATEMENT);
        parseSnippetWithErrors("a == != b;", STATEMENT);
        parseSnippetWithErrors("++a == + != ++b;", STATEMENT);
    }


}
