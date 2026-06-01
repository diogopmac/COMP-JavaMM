package pt.up.fe.comp2026.ast;

import com.google.gson.internal.bind.util.ISO8601Utils;
import pt.up.fe.comp.jmm.analysis.table.MethodSymbol;
import pt.up.fe.comp.jmm.analysis.table.Signature;
import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.reflection.Importer;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmPrimitiveType;
import pt.up.fe.comp.jmm.analysis.table.type.JmmType;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmArrayType;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmClassType;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2026.jmm.ast.JmmAttributes;
import pt.up.fe.comp2026.jmm.ast.JmmKind;
import pt.up.fe.comp2026.symboltable.JmmSymbolTable;
import pt.up.fe.specs.util.SpecsCheck;
import pt.up.fe.specs.util.exceptions.NotImplementedException;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static pt.up.fe.comp2026.jmm.ast.JmmKind.*;
import static pt.up.fe.comp2026.analysis.UndeclaredCall.*;


/**
 * Utility methods regarding types.
 */
public class TypeUtils {


    private final JmmSymbolTable table;

    public TypeUtils(SymbolTable table) {
        this.table = (JmmSymbolTable) table;
    }

    public static TypeUtils with(SymbolTable table) {
        return new TypeUtils(table);
    }

    public static JmmPrimitiveType intType() {
        return JmmPrimitiveType.INT;
    }

    public static JmmPrimitiveType booleanType() {
        return JmmPrimitiveType.BOOLEAN;
    }

    public static JmmPrimitiveType voidType() {
        return JmmPrimitiveType.VOID;
    }

    public static JmmType convertType(JmmNode typeNode) {
        assert (TYPE.check(typeNode));

        var type = typeNode.getKind().getKey();

        return switch(type) {
            case "ID", "String" -> {
                var name = typeNode.get("name");
                yield JmmClassType.ofInstance(name, false);
            }
            case "Array" -> {
                var baseTypeNode = typeNode.getChild(0);
                var baseType = convertType(baseTypeNode);
                yield JmmArrayType.of(baseType);
            }
            default -> {
                var name = typeNode.get("name");
                yield JmmPrimitiveType.fromString(name).orElseThrow();
            }
        };
    }

    /**
     * Gets the {@link JmmType} of an arbitrary expression.
     *
     * @param expr
     * @return
     */
    public JmmType getExprType(JmmNode expr) {
        return switch (expr.getKind()) {
            case INTEGER_LITERAL -> intType();
            case BOOLEAN_LITERAL -> booleanType();
            case BINARY_OP -> getBinExprType(expr);
            case UNARY_OP -> getUniExprType(expr);
            case VAR_REF_EXPR -> getVarExprType(expr);
            case NEGATION -> booleanType();
            case PARENTHESIS_EXPR -> getExprType(expr.getChildren().getFirst());
            case NEW_OBJECT -> JmmClassType.ofInstance(expr.get("name"), false);
            case FUNCTION_CALL -> getMethodCallType(expr);
            case THIS -> JmmClassType.ofInstance(table.getFullyQualifiedName(), false);
            case LENGTH -> intType();
            case ACCESS_ARRAY -> {
                var arrayType = getExprType(expr.getChild(0));
                if (arrayType.isArray()) yield arrayType.asArray().itemType();
                yield intType();
            }
            case NEW_ARRAY -> JmmArrayType.of(JmmPrimitiveType.INT);
            case NEW_EMPTY_ARRAY -> {
                int filledDims = 1 + expr.getObjectAsList("filled", Object.class).size();
                int emptyDims = expr.getObjectAsList("empty", Object.class).size();
                int totalDims = filledDims + emptyDims;
                JmmType type = JmmPrimitiveType.INT;
                for (int i = 0; i < totalDims; i++) {
                    type = JmmArrayType.of(type);
                }
                yield type;
            }
            case NEW_EMPTY_ARRAY_INVALID -> {
                int emptyDims = 1 + expr.getObjectAsList("empty", Object.class).size();
                JmmType type = JmmPrimitiveType.INT;
                for (int i = 0; i < emptyDims; i++) {
                    type = JmmArrayType.of(type);
                }
                yield type;
            }
            default ->
                    throw new UnsupportedOperationException("Can't compute type for expression kind '" + expr.getKind() + "'");
        };
    }

    public Signature getMethodDeclSignature(JmmNode methodDecl) {
        // Ensure given node is a MethodDecl
        METHOD_DECL.check(methodDecl);

        // Get name of the method
        var methodName = methodDecl.get("name");

        var params = methodDecl.getChildren(PARAMS).getFirst()
                .getChildren(PARAM).stream()
                .map(param -> {
                    var typeNode = param.getChildren(TYPE).getFirst();
                    var type = convertType(typeNode);
                    if (type instanceof JmmClassType ct) {
                        if (Objects.equals(ct.name(), table.getClassName())) {
                            return JmmClassType.ofInstance(table.getFullyQualifiedName(), false);
                        }
                        return table.getImports().stream()
                                .filter(imp -> imp.endsWith(ct.name()))
                                .findFirst()
                                .map(imp -> JmmClassType.ofInstance(imp, true))
                                .orElse(ct);
                    }
                    return type;
                })
                .toList();

        // Create method signature with method name and types of parameters
        return new Signature(methodName, params);
    }


    private JmmType getBinExprType(JmmNode binaryExpr) {

        // Get operator
        String operator = binaryExpr.get("op");

        return switch (operator) {
            case "+", "*", "-", "/", "%" -> intType();
            case "==", "!=", "<", ">", "<=", ">=", "&&", "||" -> booleanType();
            default ->
                    throw new RuntimeException("Unknown operator '" + operator + "' of expression '" + binaryExpr + "'");
        };
    }

    private JmmType getUniExprType(JmmNode unaryExpr) {
        String operator = unaryExpr.get("op");

        return switch(operator) {
            case "++", "--", "+", "-" -> intType();
            default ->
                    throw new RuntimeException("Unknown operator '" + operator + "' of expression '" + unaryExpr + "'");
        };
    }

    public JmmType getVarType(String varName, JmmNode varRef) {
        JmmNode methodNode = varRef;
        while (methodNode != null && !JmmKind.METHOD_DECL.check(methodNode)) {
            methodNode = methodNode.getParent();
        }
        if (methodNode == null) {
            throw new RuntimeException("Variable reference not inside a method: " + varName);
        }

        var signature = getMethodDeclSignature(methodNode);
        var method = table.getMethod(signature).orElseThrow(
                () -> new RuntimeException("Method not found in symbol table: " + signature)
        );

        var local = method.getLocalVariable(varName);
        if (local.isPresent()) return local.get().type();

        var param = method.getParameter(varName);
        if (param.isPresent()) return param.get().type();

        var field = table.getField(varName);
        if (field.isPresent()) return field.get().type();

        throw new RuntimeException("Variable not found: " + varName);
    }

    private JmmType getVarExprType(JmmNode varRefExpr) {
        return getVarType(varRefExpr.get("name"), varRefExpr);
    }

    private JmmType getMethodCallType(JmmNode functionCall) {
        var methodName = functionCall.get("name");
        var children = functionCall.getChildren();
        Importer importer = Importer.fromThisClassPath();

        JmmNode firstChild = children.isEmpty() ? null : children.getFirst();
        JmmNode receiver = firstChild == null ? null : unwrapParenthesis(firstChild);
        boolean hasReceiver = receiver != null && isReceiver(receiver, table);

        if (!hasReceiver) {
            var method = table.getMethods().stream()
                    .filter(m -> m.name().equals(methodName))
                    .findFirst();
            if (method.isPresent()) {
                return method.get().returnType();
            }
            String extName = table.getSuperFullyQualifiedName();
            if (extName != null) {
                var superTable = importer.getSymbolTableOf(extName)
                        .or(() -> importer.tryImplicitImport(extName));

                if (superTable.isPresent()) {
                    var importedMethod = superTable.get().getMethods(methodName).stream().findFirst();
                    if (importedMethod.isPresent()) {
                        return importedMethod.get().returnType();
                    }
                }
            }

            throw new RuntimeException("Method not found: " + methodName);
        }

        JmmType receiverType;
        try {
            receiverType = getExprType(receiver);
        } // It can possibly be a class name, since getExprType does not return class
        catch (RuntimeException e) {
            if (JmmKind.VAR_REF_EXPR.check(receiver)) {
                String possibleClassName = receiver.get("name");

                if (Objects.equals(possibleClassName, table.getClassName())) {
                    var method = table.getMethods().stream()
                            .filter(m -> m.name().equals(methodName))
                            .findFirst()
                            .orElseThrow(() -> new RuntimeException("Method not found: " + methodName));
                    return method.returnType();
                }

                for (String imp : table.getImports()) {
                    if (imp.endsWith(possibleClassName)) {

                        var importedTable = importer.getSymbolTableOf(imp);
                        if (importedTable.isPresent()) {
                            var methods = importedTable.get().getMethods(methodName);
                            if (!methods.isEmpty()) {
                                return methods.getFirst().returnType();
                            }
                        }
                    }
                }

                var implicitTable = importer.tryImplicitImport(possibleClassName);
                if (implicitTable.isPresent()) {
                    var methods = implicitTable.get().getMethods(methodName);
                    if (!methods.isEmpty()) {
                        return methods.getFirst().returnType();
                    }
                }
            }
            throw new RuntimeException("Method not found: " + methodName);
        }

        if (receiverType instanceof JmmClassType ct) {
            String className = ct.fullyQualifiedName();

            var importedTable = importer.getSymbolTableOf(className)
                    .or(() -> importer.tryImplicitImport(className));

            if (importedTable.isPresent()) {
                var methods = importedTable.get().getMethods(methodName);
                if (!methods.isEmpty()) {
                    return methods.getFirst().returnType();
                }
                String superName = importedTable.get().getSuperFullyQualifiedName();
                if (superName != null) {
                    var superTable = importer.getSymbolTableOf(superName)
                            .or(() -> importer.tryImplicitImport(superName));
                    if (superTable.isPresent()) {
                        var superMethods = superTable.get().getMethods(methodName);
                        if (!superMethods.isEmpty()) {
                            return superMethods.getFirst().returnType();
                        }
                    }
                }
            }
            if (className.equals(table.getFullyQualifiedName()) || className.endsWith(table.getClassName())) {
                String superName = table.getSuperFullyQualifiedName();
                if (superName != null) {
                    var superTable = importer.getSymbolTableOf(superName)
                            .or(() -> importer.tryImplicitImport(superName));
                    if (superTable.isPresent()) {
                        var superMethods = superTable.get().getMethods(methodName);
                        if (!superMethods.isEmpty()) {
                            return superMethods.getFirst().returnType();
                        }
                    }
                }
            }
        }

        if (JmmKind.NEW_OBJECT.check(receiver)) {
            String className = receiver.get("name");

            Optional<String> fullyQualifiedName = table.getImportedFullyQualifiedName(className);

            if (fullyQualifiedName.isPresent()) {
                Optional<SymbolTable> importedTable = importer.getSymbolTableOf(fullyQualifiedName.get());
                if (importedTable.isPresent()) {
                    var methods = importedTable.get().getMethods(methodName);
                    if (!methods.isEmpty()) {
                        return methods.getFirst().returnType();
                    }
                }
            }

            Optional<SymbolTable> implicitTable = importer.tryImplicitImport(className);
            if (implicitTable.isPresent()) {
                var methods = implicitTable.get().getMethods(methodName);
                if (!methods.isEmpty()) {
                    return methods.getFirst().returnType();
                }
            }

            var method = table.getMethods().stream()
                    .filter(m -> m.name().equals(methodName))
                    .findFirst()
                    .orElseThrow(() -> new RuntimeException("Method not found: " + methodName));

            return method.returnType();
        }

        var method = table.getMethods().stream()
                .filter(m -> m.name().equals(methodName))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("Method not found: " + methodName));

        return method.returnType();

    }

    private JmmNode unwrapParenthesis(JmmNode node) {
        while (JmmKind.PARENTHESIS_EXPR.check(node)) {
            node = node.getChild(0);
        }
        return node;
    }

    public boolean isLocalOrParam(String varName, JmmNode varRef) {
        JmmNode methodNode = varRef;
        while (methodNode != null && !JmmKind.METHOD_DECL.check(methodNode)) {
            methodNode = methodNode.getParent();
        }
        if (methodNode == null) return false;

        var method = table.getMethod(getMethodDeclSignature(methodNode));
        if (method.isEmpty()) return false;

        return method.get().getLocalVariable(varName).isPresent() || method.get().getParameter(varName).isPresent();
    }

}
