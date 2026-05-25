package cp1.core.semantics.methods;

import org.junit.Test;
import pt.up.fe.comp.test.env.JmmTestEnv;

public class DuplicateFieldsTest extends JmmTestEnv {
    private static final String BASE_PATH = "cp1/core/semantics/methods/jmm/";
    private static final String RESOURCES_LOCATION = "test";

    public DuplicateFieldsTest() { super(BASE_PATH, RESOURCES_LOCATION); }

    @Test
    public void testDuplicateFields() {
        setDescription("Classes cannot declare multiple fields with the same name.");
        semantics("DuplicateFieldsClass.jmm", true);
    }

    @Test
    public void testDuplicateFieldsWithDifferentTypes() {
        setDescription("Classes cannot declare multiple fields with the same name, despite different types.");
        semantics("DuplicateFieldsClass.jmm", true);
    }
}
