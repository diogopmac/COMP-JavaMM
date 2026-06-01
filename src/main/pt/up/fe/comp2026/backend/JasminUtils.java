package pt.up.fe.comp2026.backend;

import org.specs.comp.ollir.*;
import org.specs.comp.ollir.type.*;
import pt.up.fe.comp.jmm.analysis.table.reflection.Importer;
import pt.up.fe.comp.jmm.ollir.OllirResult;
import pt.up.fe.specs.util.SpecsCheck;
import pt.up.fe.specs.util.exceptions.NotImplementedException;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class JasminUtils {

    private final OllirResult ollirResult;

    private final Map<String, String> fullClassnames;

    private final Importer importer;

    private static final Set<String> JASMIN_KEYWORDS = Set.of("field", "method", "class", "interface",
            "super", "static", "public", "private", "protected", "final"
    );

    public JasminUtils(OllirResult ollirResult) {
        this.ollirResult = ollirResult;
        this.importer = Importer.fromThisClassPath();
        // Build imports table
        fullClassnames = new HashMap<>();

        // Predefined classnames
        fullClassnames.put("this", ollirResult.getOllirClass().getClassName());
        // This will be get caught as STRING OLLIR element type.
        // And classes cannot be named String, since it is an OLLIR reserved keyword
        //imports.put("String", "java/lang/String");

        // String is not a keyword in our grammar (we use lowercase 'string'),
        // so capital-S String is treated as a ClassType and needs explicit mapping.
        fullClassnames.put("String", "java/lang/String");

        fullClassnames.put(ollirResult.getOllirClass().getClassName(),
                ollirResult.getOllirClass().getClassFullyQualifiedName().replace('.', '/'));

        fullClassnames.put("Object", "java/lang/Object");

        for (var fullImport : ollirResult.getOllirClass().getImports()) {
            var splitted = fullImport.split("\\.");

            // Last element will be the key
            var key = splitted[splitted.length - 1];
            fullClassnames.put(key, fullImport.replace('.', '/'));
        }
    }



    public String getTypePrefix(Type type) {
        if (type instanceof BuiltinType builtinType) {
            return switch (builtinType.getKind()) {
                case INT32, BOOLEAN -> "i";
                case VOID -> "";
                default ->
                        throw new RuntimeException("Not implemented for element type '" + builtinType.getKind() + "'");
            };
        }
        if (type instanceof ClassType) {
            return "a";
        }

        throw new RuntimeException("Not implemented for element type '" + type + "'");
    }

    public String getTypeDescriptor(Type type) {

        if (type instanceof BuiltinType builtinType) {
            return switch (builtinType.getKind()) {
                case INT32 -> "I";
                case BOOLEAN -> "Z";
                case VOID -> "V";
                default ->
                        throw new RuntimeException("Not implemented for element type '" + builtinType.getKind() + "'");
            };
        }
        if (type instanceof ClassType classType) {
            var name = classType.getName();
            var fullName = getFullClassName(name);
            return "L" + fullName + ";";
        }
        if (type instanceof ArrayType arrayType) {
            if (arrayType.getElementType() instanceof BuiltinType builtinType) {
                return "[" + switch (builtinType.getKind()) {
                    case INT32 -> "I";
                    case BOOLEAN -> "Z";
                    case VOID -> "V";
                    default ->
                            throw new RuntimeException("Not implemented for element type '" + builtinType.getKind() + "'");
                };
            }
        }

        throw new RuntimeException("Not implemented for element type '" + type + "'");
    }

    public String getFullClassName(String name) {
        return fullClassnames.getOrDefault(name, name).replace('.', '/');
    }


    public String getModifier(AccessModifier accessModifier) {
        return accessModifier.name().toLowerCase() + " ";
    }

    public String getLoad(Descriptor reg) {
        var prefix = getTypePrefix(reg.getVarType());
        var value = reg.getVirtualReg();

        if (value <= 3) {
            return prefix + "load_" + value;
        }

        return prefix + "load " + value;
    }

    public String getStore(Descriptor reg) {
        var prefix = getTypePrefix(reg.getVarType());
        var value = reg.getVirtualReg();

        if (value <= 3) {
            return prefix + "store_" + value;
        }

        return prefix + "store " + value;
    }

    public String sanitizeId(String id) {
        // If id is an JASMIN keyword, return a string literal with the id
        if (JASMIN_KEYWORDS.contains(id)) {
            char first = id.charAt(0);
            return String.format("\\u%04x", (int) first) + id.substring(1);
        }

        return id;
    }


}
