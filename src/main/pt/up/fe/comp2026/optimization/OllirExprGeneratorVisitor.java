package pt.up.fe.comp2026.optimization;

import pt.up.fe.comp.jmm.analysis.table.MethodSymbol;
import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.reflection.Importer;
import pt.up.fe.comp.jmm.analysis.table.type.JmmType;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmPrimitiveType;
import pt.up.fe.comp.jmm.ast.AJmmVisitor;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import static pt.up.fe.comp2026.analysis.UndeclaredCall.*;

import static pt.up.fe.comp2026.jmm.ast.JmmKind.*;

/**
 * Generates OLLIR code from JmmNodes that are expressions.
 */
public class OllirExprGeneratorVisitor extends AJmmVisitor<Void, OllirExprResult> {

    private static final String SPACE = " ";
    private static final String ASSIGN = ":=";
    private final String END_STMT = ";\n";
    private final String COMMA = ",";
    private final String L_PARENTHESIS = "(";
    private final String R_PARENTHESIS = ")";

    private final SymbolTable table;

    private final TypeUtils types;
    private final OptUtils ollirTypes;

    private final Importer importer;


    public OllirExprGeneratorVisitor(SymbolTable table, OptUtils ollirTypes) {
        this.table = table;
        this.types = new TypeUtils(table);
        this.ollirTypes = ollirTypes; // We need to pass ollirTypes, to ensure labels are unique
        this.importer = Importer.fromThisClassPath();
    }


    @Override
    protected void buildVisitor() {
        addVisit(VAR_REF_EXPR, this::visitVarRef);
        addVisit(PARENTHESIS_EXPR, this::visitParenthesisExpr);
        addVisit(NEGATION, this::visitNegationExpr);
        addVisit(BINARY_OP, this::visitBinExpr);
        addVisit(UNARY_OP, this::visitUniExpr);
        addVisit(INTEGER_LITERAL, this::visitInteger);
        addVisit(BOOLEAN_LITERAL, this::visitBoolean);
        addVisit(THIS, this::visitThis);
        addVisit(FUNCTION_CALL, this::visitFunctionCall);
        addVisit(NEW_OBJECT, this::visitNewObject);
        addVisit(NEW_EMPTY_ARRAY, this::visitEmptyArray);
        addVisit(ACCESS_ARRAY, this::visitAccessArray);
        addVisit(LENGTH, this::visitArrayLength);
        addVisit(NEW_ARRAY, this::visitArrayInitializer);
    }

    private OllirExprResult visitThis(JmmNode node, Void unused) {
        var type = types.getExprType(node);
        String ollirThisType = ollirTypes.toOllirType(type);
        String code = "this" + ollirThisType;
        return new OllirExprResult(code);
    }

    private OllirExprResult visitNewObject(JmmNode object, Void unused) {
        var type = types.getExprType(object);
        var ollirType = ollirTypes.toOllirType(type);
        var temp = ollirTypes.nextTemp() + ollirType;
        var children = object.getChildren();

        String objectName = object.get("name");

        var computation = new StringBuilder();

        String argsCodes = extractArguments(children, computation, true, "<init>", null, objectName);

        computation.append(temp).append(" := ").append(ollirType)
                .append(" new(").append(objectName).append(")").append(ollirType).append(";\n");
        computation.append("invokespecial(").append(temp);

        if (argsCodes != null) computation.append(", \"<init>\", ").append(argsCodes);
        else computation.append(", \"<init>\"");

        computation.append(").V;\n");

        return new OllirExprResult(temp, computation);
    }

    private OllirExprResult visitArrayInitializer(JmmNode node, Void unused) {
        var elements = node.getChildren();

        var type = types.getExprType(node);
        String ollirType = ollirTypes.toOllirType(type);

        var elemType = type.asArray().itemType();
        String elemOllirType = ollirTypes.toOllirType(elemType);

        String temp = ollirTypes.nextTemp() + ollirType;

        StringBuilder computation = new StringBuilder();

        int size = elements.size();

        computation.append(temp)
                .append(" :=").append(ollirType)
                .append(" new(array, ")
                .append(size).append(elemOllirType)
                .append(")")
                .append(ollirType)
                .append(";\n");

        for (int i = 0; i < size; i++) {
            var elem = visit(elements.get(i));

            computation.append(elem.getComputation());

            computation.append(temp)
                    .append("[")
                    .append(i).append(elemOllirType)
                    .append("]")
                    .append(elemOllirType)
                    .append(" :=")
                    .append(elemOllirType)
                    .append(" ")
                    .append(elem.getCode())
                    .append(";\n");
        }

        return new OllirExprResult(temp, computation);
    }

    private OllirExprResult visitArrayLength(JmmNode node, Void unused) {
        var lhs = visit(node.getChild(0));

        var type = types.getExprType(node);
        var ollirType = ollirTypes.toOllirType(type);
        var temp = ollirTypes.nextTemp() + ollirType;

        var computation = new StringBuilder();
        computation.append(lhs.getComputation());

        computation.append(temp).append(SPACE).append(ASSIGN).append(ollirType).append(SPACE);
        computation.append("arraylength(").append(lhs.getCode()).append(")");
        computation.append(ollirType).append(END_STMT);

        return new OllirExprResult(temp, computation);
    }

    private OllirExprResult visitFunctionCall(JmmNode node, Void unused) {
        var children = node.getChildren();
        String methodName = node.get("name");
        JmmType returnType = types.getExprType(node);
        String returnOllirType = ollirTypes.toOllirType(returnType);
        String temp = ollirTypes.nextTemp() + returnOllirType;

        StringBuilder computation = new StringBuilder();

        JmmNode firstChild = children.isEmpty() ? null : children.getFirst();
        JmmNode firstReceiver = firstChild == null ? null : unwrapParenthesis(firstChild);

        boolean hasReceiver = firstReceiver != null && isReceiver(firstReceiver, table);

        if (!hasReceiver) {
            String argsCodes = extractArguments(children, computation, true, methodName, (JmmNode) null);

            if (returnType == JmmPrimitiveType.VOID) {
                getThisCodes(methodName, returnOllirType, computation, argsCodes);
                return new OllirExprResult("", computation);
            }
            computation.append(temp).append(SPACE).append(ASSIGN).append(returnOllirType).append(SPACE);
            getThisCodes(methodName, returnOllirType, computation, argsCodes);
            System.out.println(computation);
            return new OllirExprResult(temp, computation);
        }

        var receiverNode = children.getFirst();
        boolean imported = receiverNode.getKind().equals(VAR_REF_EXPR) && (
                Objects.equals(receiverNode.get("name"), table.getClassName()) ||
                table.getImports().stream()
                        .anyMatch(imp -> imp.endsWith("." + receiverNode.get("name")) || imp.equals(receiverNode.get("name")))
        );

        if (imported) {
            String receiverName = ollirTypes.sanitizeId(receiverNode.get("name"));

            var argsCodes = extractArguments(children, computation, false, methodName,
                    table.getImportedFullyQualifiedName(receiverName).orElse(receiverName));

            if (returnType == JmmPrimitiveType.VOID) {
                computation.append("invokestatic(").append(receiverName)
                        .append(COMMA).append(SPACE).append("\"")
                        .append(methodName).append("\"");
                if (argsCodes != null && !argsCodes.isEmpty()) computation.append(COMMA).append(SPACE).append(argsCodes);
                computation.append(R_PARENTHESIS).append(returnOllirType).append(END_STMT);
                return new OllirExprResult("", computation);
            }

            computation.append(temp);
            computation.append(SPACE);
            computation.append(ASSIGN);
            computation.append(returnOllirType);
            computation.append(SPACE);

            computation.append("invokestatic(");
            computation.append(receiverName);
            computation.append(COMMA);
            computation.append(SPACE);
            computation.append("\"").append(methodName).append("\"");

            if (argsCodes != null && !argsCodes.isEmpty()) computation.append(COMMA).append(SPACE).append(argsCodes);

            computation.append(R_PARENTHESIS).append(returnOllirType).append(END_STMT);

            return new OllirExprResult(temp, computation);
        }

        var receiver = visit(children.getFirst());
        computation.append(receiver.getComputation());

        var argsCodes = extractArguments(children, computation, false, methodName, children.getFirst());

        if (returnType == JmmPrimitiveType.VOID) {
            computation.append("invokevirtual(").append(receiver.getCode())
                    .append(COMMA).append(SPACE).append("\"")
                    .append(methodName).append("\"");
            if (argsCodes != null && !argsCodes.isEmpty()) computation.append(COMMA).append(SPACE).append(argsCodes);
            computation.append(R_PARENTHESIS).append(returnOllirType).append(END_STMT);
            return new OllirExprResult("", computation);
        }

        computation.append(temp);
        computation.append(SPACE);
        computation.append(ASSIGN);
        computation.append(returnOllirType);
        computation.append(SPACE);

        computation.append("invokevirtual(");
        computation.append(receiver.getCode());
        computation.append(COMMA);
        computation.append(SPACE);
        computation.append("\"").append(methodName).append("\"");

        if (argsCodes != null && !argsCodes.isEmpty()) computation.append(COMMA).append(SPACE).append(argsCodes);

        computation.append(R_PARENTHESIS).append(returnOllirType).append(END_STMT);
        return new OllirExprResult(temp, computation);
    }

    private OllirExprResult visitEmptyArray(JmmNode node, Void unused) {

        var type = types.getExprType(node);
        String ollirArrayType = ollirTypes.toOllirType(type);

        var temp = ollirTypes.nextTemp() + ollirArrayType;

        var computation = new StringBuilder();

        List<String> dimensions = new ArrayList<>();

        for (var child : node.getChildren()) {

            var dimExpr = visit(child);

            computation.append(dimExpr.getComputation());
            dimensions.add(dimExpr.getCode());
        }

        computation.append(temp)
                .append(" :=")
                .append(ollirArrayType)
                .append(" new(array, ")
                .append(String.join(", ", dimensions))
                .append(")")
                .append(ollirArrayType)
                .append(END_STMT);

        return new OllirExprResult(temp, computation);
    }

    private OllirExprResult visitAccessArray(JmmNode node, Void unused) {
        var arrayExpr = visit(node.getChild(0));
        var arrayAccess = visit(node.getChild(1));

        var type = types.getExprType(node);
        String ollirArrayType = ollirTypes.toOllirType(type);
        var temp = ollirTypes.nextTemp() + ollirArrayType;

        var computation = new StringBuilder();

        computation.append(arrayExpr.getComputation());
        computation.append(arrayAccess.getComputation());

        computation.append(temp).append(" :=").append(ollirArrayType);
        computation.append(SPACE).append(arrayExpr.getCode());
        computation.append("[").append(arrayAccess.getCode()).append("]");
        computation.append(ollirArrayType).append(END_STMT);

        return new OllirExprResult(temp, computation);
    }

    private OllirExprResult visitInteger(JmmNode node, Void unused) {
        var intType = TypeUtils.intType();
        String ollirIntType = ollirTypes.toOllirType(intType);
        String code = node.get("value") + ollirIntType;
        return new OllirExprResult(code);
    }

    private OllirExprResult visitBoolean(JmmNode node, Void unused) {
        var boolType = TypeUtils.booleanType();
        String ollirBoolType = ollirTypes.toOllirType(boolType);
        String boolNumber = node.get("value").equals("true") ? "1" : "0";
        String code =  boolNumber + ollirBoolType;
        return new OllirExprResult(code);
    }

    private OllirExprResult visitParenthesisExpr(JmmNode node, Void unused) {
        var expr = visit(node.getChild(0));
        return new OllirExprResult(expr.getCode(), expr.getComputation());
    }

    private OllirExprResult visitNegationExpr(JmmNode node, Void unused) {
        var rhs = visit(node.getChild(0));

        var computation = new StringBuilder();

        computation.append(rhs.getComputation());

        JmmType type = types.getExprType(node);
        String resOllirType = ollirTypes.toOllirType(type);
        String code = ollirTypes.nextTemp() + resOllirType;

        computation.append(code).append(SPACE)
                .append(ASSIGN).append(resOllirType).append(SPACE);

        computation.append("!").append(ollirTypes.toOllirType(type)).append(SPACE)
                .append(rhs.getCode()).append(END_STMT);

        return new OllirExprResult(code, computation);
    }

    private OllirExprResult visitAndExpr(JmmNode node, Void unused) {
        String trueLabel = ollirTypes.nextTemp("if_true");
        String endLabel = ollirTypes.nextTemp("if_exit");

        JmmType boolType = TypeUtils.booleanType();
        String boolOllirType = ollirTypes.toOllirType(boolType);
        String temp = ollirTypes.nextTemp() + boolOllirType;

        var lhs = visit(node.getChild(0));
        var rhs = visit(node.getChild(1));

        StringBuilder computation = new StringBuilder();

        computation.append(lhs.getComputation());
        computation.append("if (");
        computation.append(lhs.getCode());
        computation.append(") goto ");
        computation.append(trueLabel);
        computation.append(END_STMT);

        // false case
        computation.append(temp).append(SPACE).append(ASSIGN).append(boolOllirType).append(SPACE)
                .append("0").append(boolOllirType).append(END_STMT);
        computation.append("goto ").append(endLabel).append(END_STMT);

        // true case
        computation.append(trueLabel).append(":\n");
        computation.append(rhs.getComputation());
        computation.append(temp).append(SPACE).append(ASSIGN).append(boolOllirType).append(SPACE)
                .append(rhs.getCode()).append(END_STMT);

        computation.append(endLabel).append(":\n");

        return new OllirExprResult(temp, computation);
    }

    private OllirExprResult visitOrExpr(JmmNode node, Void unused) {
        String trueLabel = ollirTypes.nextTemp("if_true");
        String endLabel = ollirTypes.nextTemp("if_exit");

        JmmType boolType = TypeUtils.booleanType();
        String boolOllirType = ollirTypes.toOllirType(boolType);
        String temp = ollirTypes.nextTemp() + boolOllirType;

        var lhs = visit(node.getChild(0));
        var rhs = visit(node.getChild(1));

        StringBuilder computation = new StringBuilder();

        computation.append(lhs.getComputation());
        computation.append("if (");
        computation.append(lhs.getCode());
        computation.append(") goto ");
        computation.append(trueLabel).append(END_STMT);

        // false case
        computation.append(rhs.getComputation());
        computation.append(temp).append(SPACE).append(ASSIGN).append(boolOllirType).append(SPACE)
                .append(rhs.getCode()).append(END_STMT);
        computation.append("goto ").append(endLabel).append(END_STMT);

        // true case
        computation.append(trueLabel).append(":\n");
        computation.append(temp).append(SPACE).append(ASSIGN).append(boolOllirType).append(SPACE)
                .append("1").append(boolOllirType).append(END_STMT);

        computation.append(endLabel).append(":\n");

        return new OllirExprResult(temp, computation);
    }

    private OllirExprResult visitBinExpr(JmmNode node, Void unused) {
        var op = node.get("op");

        if (op.equals("&&")) {
            return visitAndExpr(node, unused);
        } else if (op.equals("||")) {
            return visitOrExpr(node, unused);
        }

        var lhs = visit(node.getChild(0));
        var rhs = visit(node.getChild(1));

        StringBuilder computation = new StringBuilder();

        // code to compute the children
        computation.append(lhs.getComputation());
        computation.append(rhs.getComputation());

        // code to compute self
        JmmType resType = types.getExprType(node);
        String resOllirType = ollirTypes.toOllirType(resType);
        String code = ollirTypes.nextTemp() + resOllirType;

        computation.append(code).append(SPACE)
                .append(ASSIGN).append(resOllirType).append(SPACE)
                .append(lhs.getCode()).append(SPACE);

        JmmType type = types.getExprType(node);
        computation.append(op).append(ollirTypes.toOllirType(type)).append(SPACE)
                .append(rhs.getCode()).append(END_STMT);

        return new OllirExprResult(code, computation);
    }

    private OllirExprResult visitUniExpr(JmmNode node, Void unused) {
        var op = node.get("op");
        var rhs = visit(node.getChild(0));

        var computation = new StringBuilder();

        computation.append(rhs.getComputation());

        JmmType type = types.getExprType(node);
        String resOllirType = ollirTypes.toOllirType(type);
        String code = ollirTypes.nextTemp() + resOllirType;

        if (op.equals("+")) {
            return rhs;
        }

        if (op.equals("-")) {
            computation.append(code).append(SPACE).append(ASSIGN).append(resOllirType).append(SPACE)
                    .append("0").append(resOllirType).append(SPACE)
                    .append("-").append(resOllirType).append(SPACE)
                    .append(rhs.getCode()).append(END_STMT);
            return new OllirExprResult(code, computation);
        }

        JmmNode child = node.getChild(0);
        while (PARENTHESIS_EXPR.check(child)) {
            child = child.getChild(0);
        }

        String incrementOp = op.equals("++") ? "+" : "-";

        // ++a / --a
        if (VAR_REF_EXPR.check(child)) {

            String varName = child.get("name");
            String varCode = ollirTypes.sanitizeId(varName) + resOllirType;

            computation.append(varCode).append(SPACE)
                    .append(ASSIGN).append(resOllirType).append(SPACE)
                    .append(varCode).append(SPACE)
                    .append(incrementOp).append(resOllirType).append(SPACE)
                    .append("1").append(resOllirType)
                    .append(END_STMT);

            return new OllirExprResult(varCode, computation);
        }

        // ++b[i] / --b[i]
        if (ACCESS_ARRAY.check(child)) {

            var arrayExpr = visit(child.getChild(0));
            var indexExpr = visit(child.getChild(1));

            computation.append(arrayExpr.getComputation());
            computation.append(indexExpr.getComputation());

            String readTemp = ollirTypes.nextTemp() + resOllirType;
            String resultTemp = ollirTypes.nextTemp() + resOllirType;

            computation.append(readTemp)
                    .append(SPACE)
                    .append(ASSIGN).append(resOllirType)
                    .append(SPACE)
                    .append(arrayExpr.getCode())
                    .append("[")
                    .append(indexExpr.getCode())
                    .append("]")
                    .append(resOllirType)
                    .append(END_STMT);

            computation.append(resultTemp)
                    .append(SPACE)
                    .append(ASSIGN).append(resOllirType)
                    .append(SPACE)
                    .append(readTemp)
                    .append(SPACE)
                    .append(incrementOp).append(resOllirType)
                    .append(SPACE)
                    .append("1").append(resOllirType)
                    .append(END_STMT);

            computation.append(arrayExpr.getCode())
                    .append("[")
                    .append(indexExpr.getCode())
                    .append("]")
                    .append(resOllirType)
                    .append(SPACE)
                    .append(ASSIGN).append(resOllirType)
                    .append(SPACE)
                    .append(resultTemp)
                    .append(END_STMT);

            return new OllirExprResult(resultTemp, computation);
        }

        return rhs;
    }

    private OllirExprResult visitVarRef(JmmNode node, Void unused) {
        var id = ollirTypes.sanitizeId(node.get("name"));

        if (!types.isLocalOrParam(node.get("name"), node) && table.getField(node.get("name")).isPresent()) {
            JmmType type = types.getExprType(node);
            String ollirType = ollirTypes.toOllirType(type);

            StringBuilder computation = new StringBuilder();
            String temp = ollirTypes.nextTemp() + ollirType;

            computation.append(temp);
            computation.append(SPACE);

            computation.append(ASSIGN);
            computation.append(ollirType);
            computation.append(SPACE);

            computation.append("getfield");
            computation.append(L_PARENTHESIS);
            computation.append("this.");
            computation.append(table.getClassName());
            computation.append(COMMA);
            computation.append(SPACE);

            computation.append(id);
            computation.append(ollirType);
            computation.append(R_PARENTHESIS);
            computation.append(ollirType);
            computation.append(END_STMT);

            return new OllirExprResult(temp, computation);
        }

        boolean isImport = table.getImports().stream()
                .anyMatch(imp -> imp.endsWith("." + node.get("name")) || imp.equals(node.get("name")));

        if (isImport) {
            return new OllirExprResult(id);
        }

        JmmType type = types.getExprType(node);
        String ollirType = ollirTypes.toOllirType(type);

        return new OllirExprResult(id + ollirType);
    }

    private void getThisCodes(String methodName, String returnOllirType, StringBuilder computation, String argsCodes) {
        computation.append("invokevirtual(this.").append(table.getClassName())
                .append(COMMA).append(SPACE).append("\"").append(methodName).append("\"");
        if (argsCodes != null && !argsCodes.isEmpty()) computation.append(COMMA).append(SPACE).append(argsCodes);
        computation.append(R_PARENTHESIS).append(returnOllirType).append(END_STMT);
    }

    private String extractArguments(List<JmmNode> children, StringBuilder computation,
                                    boolean implicit, String methodName, JmmNode receiver) {
        return extractArguments(children, computation, implicit, methodName, receiver, null);
    }

    private String extractArguments(List<JmmNode> children, StringBuilder computation,
                                    boolean implicit, String methodName, String targetClassName) {
        return extractArguments(children, computation, implicit, methodName, null, targetClassName);
    }

    private String extractArguments(List<JmmNode> children, StringBuilder computation,
                                    boolean implicit, String methodName,
                                    JmmNode receiverNode, String targetClassName) {
        if (children.isEmpty()) return null;

        var args = (implicit) ? children.subList(0, children.size()) : children.subList(1, children.size());
        List<JmmType> paramTypes = resolveParamTypes(methodName, receiverNode, targetClassName);

        List<String> argCodes = new ArrayList<>();
        for (int i = 0; i < args.size(); i++) {
            var r = visit(args.get(i));
            computation.append(r.getComputation());

            String argCode = r.getCode();

            if (paramTypes != null && i < paramTypes.size()) {
                String paramOllirType = ollirTypes.toOllirType(paramTypes.get(i));
                String argOllirType = argCode.contains(".")
                        ? argCode.substring(argCode.lastIndexOf('.'))
                        : argCode;

                if (!argOllirType.equals(paramOllirType)) {
                    String castTemp = ollirTypes.nextTemp() + paramOllirType;
                    computation.append(castTemp)
                            .append(SPACE).append(ASSIGN).append(paramOllirType).append(SPACE)
                            .append(argCode).append(END_STMT);
                    argCode = castTemp;
                }
            }

            argCodes.add(argCode);
        }

        return argCodes.isEmpty() ? null : String.join(", ", argCodes);
    }

    private List<JmmType> resolveParamTypes(String methodName, JmmNode receiver, String targetClassName) {
        System.out.println(methodName + " " + receiver + " " + targetClassName);

        if (targetClassName != null) {
            Optional<SymbolTable> importedTable = importer.getSymbolTableOf(targetClassName);

            if (importedTable.isEmpty()) return null;
            List<MethodSymbol> candidates = importedTable.get().getMethods(methodName);

            if (candidates.isEmpty()) return null;
            return candidates.getFirst().parameters().stream().map(Symbol::type).toList();
        }

        if (receiver == null || JmmKind.THIS.check(receiver)) {
            List<MethodSymbol> candidates = table.getMethods(methodName);

            if (candidates.isEmpty()) return null;
            return candidates.getFirst().parameters()
                    .stream()
                    .map(Symbol::type)
                    .toList();
        }

        if (VAR_REF_EXPR.check(receiver)) {
            JmmType receiverType = types.getExprType(receiver);
            if (receiverType == null || !receiverType.isClass()) return null;

            String className = receiverType.asClass().fullyQualifiedName();

            Optional<SymbolTable> importedTable = importer.getSymbolTableOf(className);
            if (importedTable.isEmpty()) return null;

            List<MethodSymbol> candidates = importedTable.get().getMethods(methodName);
            if (candidates.isEmpty()) return null;
            return candidates.getFirst().parameters().stream().map(Symbol::type).toList();
        }

        return null;
    }

}
