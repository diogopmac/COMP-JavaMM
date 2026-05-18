package cp1.core.semantics.methods;

import org.junit.Test;
import pt.up.fe.comp.test.env.JmmTestEnv;

public class VoidParametersTest extends JmmTestEnv {
    private static final String BASE_PATH = "cp1/core/semantics/methods/jmm/";
    private static final String RESOURCES_LOCATION = "test";

    public VoidParametersTest() { super(BASE_PATH, RESOURCES_LOCATION); }

    @Test
    public void testVoidParameters() {
        semantics("MethodWithVoidParam.jmm", true);
    }
}
