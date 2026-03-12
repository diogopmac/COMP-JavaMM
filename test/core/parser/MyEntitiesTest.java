package core.parser;

import org.junit.Test;
import pt.up.fe.comp.test.env.JmmTestEnv;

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
        parseSnippetWithErrors("b = new Y(1argument);", STATEMENT);
        parseSnippetWithErrors("b = new Y(,argument1);", STATEMENT);
    }

}
