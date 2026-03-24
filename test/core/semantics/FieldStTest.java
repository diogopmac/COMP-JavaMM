package core.semantics;

import org.junit.Test;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmClassType;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmPrimitiveType;
import pt.up.fe.comp.test.env.JmmTestEnv;

public class FieldStTest extends JmmTestEnv {
    private static final String BASE_PATH = "core/semantics/symboltable/";
    private static final String RESOURCES_LOCATION = "test";

    public FieldStTest() { super(BASE_PATH, RESOURCES_LOCATION); }

    @Test
    public void checkInt() {
        var semantics = symbolTable("MethodsAndFields.jmm", false);
        var fields = semantics.getSymbolTable().getFields();
        super.assertEquals("Number of fields should be ${expected}, but was ${actual}", 2, fields.size());
        var checkInt = 0;

        for (var f : fields) {
            if (f.type().equals(JmmPrimitiveType.INT))
                checkInt++;
        }
        super.assertEquals("A Field of type int", 1, checkInt);
    }

    @Test
    public void checkBool() {
        var semantics = symbolTable("MethodsAndFields.jmm", false);
        var fields = semantics.getSymbolTable().getFields();
        super.assertEquals("Number of fields should be ${expected}, but was ${actual}", 2, fields.size());
        var checkBool = 0;

        for (var f : fields) {
            if (f.type().equals(JmmPrimitiveType.BOOLEAN))
                checkBool++;
        }
        super.assertEquals("A Field of type int", 1, checkBool);
    }

    @Test
    public void checkObject() {
        var semantics = symbolTable("ObjectMethod.jmm", false);
        var fields = semantics.getSymbolTable().getFields();
        super.assertEquals("Number of fields should be ${expected}, but was ${actual}", 1, fields.size());
        var checkObj = 0;

        var classObj = JmmClassType.ofInstance(qualifiedNameFor("MethodsAndFields"), false);

        for (var f : fields) {
            super.assertTrue("Field type is " + f.type() + ", but it was expected a class",
                    f.type().equals(classObj));
            if (f.type().equals(classObj))
                checkObj++;

        }

        super.assertEquals("A Field of type MethodsAndFields", 1, checkObj);
    }

    @Test
    public void checkOutsideObject() {
        var semantics = symbolTable("OutsideObjectImport.jmm", false);
        var fields = semantics.getSymbolTable().getFields();
        super.assertEquals("Number of fields should be ${expected}, but was ${actual}", 1, fields.size());
        var checkObj = 0;

        var classObj = JmmClassType.ofInstance(qualifiedNameFor("MethodsAndFields"), true);

        for (var f : fields) {
            super.assertTrue("Field type is " + f.type() + ", but it was expected a class",
                    f.type().equals(classObj));
            if (f.type().equals(classObj))
                checkObj++;

        }

        super.assertEquals("A Field of type MethodsAndFields", 1, checkObj);
    }
}
