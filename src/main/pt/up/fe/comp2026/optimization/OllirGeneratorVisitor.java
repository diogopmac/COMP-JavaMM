package pt.up.fe.comp2026.optimization;

import pt.up.fe.comp.jmm.analysis.table.MethodSymbol;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.type.JmmType;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmArrayType;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmPrimitiveType;
import pt.up.fe.comp.jmm.ast.AJmmVisitor;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.utils.Attributes;
import pt.up.fe.comp2026.ast.AccessType;
import pt.up.fe.comp2026.ast.NodeUtils;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmAttributes;
import pt.up.fe.specs.util.utilities.StringLines;

import java.util.stream.Collectors;

import static pt.up.fe.comp2026.jmm.ast.JmmKind.*;

/**
 * Generates OLLIR code from JmmNodes that are not expressions.
 */
public class OllirGeneratorVisitor extends AJmmVisitor<Void, String> {

    private static final String SPACE = " ";
    private static final String ASSIGN = ":=";
    private final String END_STMT = ";\n";
    private final String NL = "\n";
    private final String L_BRACKET = " {\n";
    private final String R_BRACKET = "}\n";
    private final String COMMA = ",";
    private final String L_PARENTHESIS = "(";
    private final String R_PARENTHESIS = ")";


    private final SymbolTable table;

    private final TypeUtils types;
    private final OptUtils ollirTypes;


    private final OllirExprGeneratorVisitor exprVisitor;

    private MethodSymbol currentMethod;

    public OllirGeneratorVisitor(SymbolTable table) {
        this.table = table;
        this.types = new TypeUtils(table);
        this.ollirTypes = new OptUtils(types);
        exprVisitor = new OllirExprGeneratorVisitor(table, ollirTypes);
        currentMethod = null;
    }


    @Override
    protected void buildVisitor() {
        addVisit(PROGRAM, this::visitProgram);
        addVisit(PACKAGE_DECL, this::visitPackageDecl);
        addVisit(CLASS_DECL, this::visitClass);
        addVisit(IMPORT_DECL, this::visitImportDecl);
        addVisit(VAR_DECL, this::simpleVarDecl);
        addVisit(PARAM, this::visitParam);
        addVisit(PARAMS, this::visitParams);
        addVisit(METHOD_DECL, this::visitMethodDecl);
        addVisit(STMT_BLOCK, this::visitBlockStmt);
        addVisit(RETURN_STMT, this::visitReturn);
        addVisit(ASSIGN_STMT, this::visitAssignStmt);
        addVisit(IF_STMT, this::visitIfStmt);
        addVisit(WHILE_STMT, this::visitWhileStmt);
        addVisit(FOR_STMT, this::visitForStmt);
        addVisit(DO_WHILE_STMT, this::visitDoWhileStmt);
        addVisit(SINGLE_STMT, this::visitSingleStmt);
//        setDefaultVisit(this::defaultVisit);
    }


    private String simpleVarDecl(JmmNode varDecl, Void unused) {
        return varDecl.get("name") + ollirTypes.toOllirType(varDecl.getObject("typeNode", JmmNode.class)) + ";";
    }

    private String visitParam(JmmNode varDecl, Void unused) {
        var varName = varDecl.get("name");
        return ollirTypes.sanitizeId(varName) + ollirTypes.toOllirType(varDecl.getObject("typeNode", JmmNode.class));
    }

    private String visitParams(JmmNode node, Void unused) {
        return node.getChildren().stream().map(this::visit).collect(Collectors.joining(", "));
    }

    private String visitPackageDecl(JmmNode packageDecl, Void unused) {
        return "package " + String.join(".", packageDecl.getObjectAsList("path", String.class)) + ";\n";
    }

    private String visitImportDecl(JmmNode importDecl, Void unused) {
        return "import " + String.join(".", importDecl.getObjectAsList("path", String.class)) + ";\n";
    }

    private String visitSingleStmt(JmmNode node, Void unused) {
        var expr = exprVisitor.visit(node.getChild(0));
        return expr.getComputation();
    }

    private String visitIfStmt(JmmNode node, Void unused) {
        String trueLabel = ollirTypes.nextTemp("if_true");
        String endLabel = ollirTypes.nextTemp("if_exit");

        var ifExpr = node.getChild(0);
        var condition = exprVisitor.visit(ifExpr.getChild(0));

        var code = new StringBuilder();

        code.append(condition.getComputation());
        code.append("if (");
        code.append(condition.getCode());
        code.append(") goto ");
        code.append(trueLabel);
        code.append(END_STMT);

        if (node.getChildren().size() > 1) {
            var elseExpr = node.getChild(1);
            var elseBody = visit(elseExpr.getChild(0));

            code.append(elseBody);
        }

        code.append("goto ");
        code.append(endLabel);
        code.append(END_STMT);

        var ifBody = visit(ifExpr.getChild(1));

        code.append(trueLabel);
        code.append(":\n");
        code.append(ifBody);
        code.append(endLabel);
        code.append(":\n");

        return code.toString();
    }

    private String visitWhileStmt(JmmNode node, Void unused) {
        String beginLabel = ollirTypes.nextTemp("loop_begin");
        String bodyLabel = ollirTypes.nextTemp("loop_body");
        String endLabel = ollirTypes.nextTemp("loop_exit");

        var condition = exprVisitor.visit(node.getChild(0));

        var code = new StringBuilder();

        code.append(beginLabel);
        code.append(":\n");

        code.append(condition.getComputation());
        code.append("if (");
        code.append(condition.getCode());
        code.append(") goto ");
        code.append(bodyLabel);
        code.append(END_STMT);

        code.append("goto ");
        code.append(endLabel);
        code.append(END_STMT);

        var body = visit(node.getChild(1));

        code.append(bodyLabel);
        code.append(":\n");
        code.append(body);
        code.append("goto ");
        code.append(beginLabel);
        code.append(END_STMT);

        code.append(endLabel);
        code.append(":\n");

        return code.toString();
    }

    private String visitForStmt(JmmNode node, Void unused) {
        String beginLabel = ollirTypes.nextTemp("loop_begin");
        String bodyLabel = ollirTypes.nextTemp("loop_body");
        String endLabel = ollirTypes.nextTemp("loop_exit");

        var code = new StringBuilder();

        if (!node.hasAttribute("var")) {
            var condition = exprVisitor.visit(node.getChild(0));
            var body = visit(node.getChild(1));
            return buildForLoop(condition, body, "", beginLabel, bodyLabel, endLabel);
        }

        var varName = node.get("var");
        var initExpr = exprVisitor.visit(node.getChild(0));
        JmmType initType = TypeUtils.with(table).getVarType(varName, node);
        var typeString = ollirTypes.toOllirType(initType);
        var varCode = ollirTypes.sanitizeId(varName) + typeString;

        code.append(initExpr.getComputation());
        code.append(varCode);
        code.append(SPACE);

        code.append(ASSIGN);
        code.append(typeString);
        code.append(SPACE);

        code.append(initExpr.getCode());
        code.append(END_STMT);

        if (node.getChildren().size() == 3) {
            var condition = exprVisitor.visit(node.getChild(1));
            var body = visit(node.getChild(2));

            code.append(buildForLoop(condition, body, "", beginLabel, bodyLabel, endLabel));
        } else {
            var condition = exprVisitor.visit(node.getChild(1));
            var updateExpr = exprVisitor.visit(node.getChild(2));
            var body = visit(node.getChild(3));

            var update = new StringBuilder();

            update.append(updateExpr.getComputation());
            update.append(varCode);
            update.append(SPACE);
            update.append(ASSIGN);
            update.append(typeString);
            update.append(SPACE);
            update.append(updateExpr.getCode());
            update.append(END_STMT);

            code.append(buildForLoop(condition, body, update.toString(), beginLabel, bodyLabel, endLabel));
        }

        return code.toString();
    }

    private String visitDoWhileStmt(JmmNode node, Void unused) {
        String bodyLabel = ollirTypes.nextTemp("loop_body");

        var condition = exprVisitor.visit(node.getChild(1));
        var body = visit(node.getChild(0));

        var code = new StringBuilder();

        code.append(bodyLabel);
        code.append(":\n");
        code.append(body);

        code.append(condition.getComputation());
        code.append("if( ");
        code.append(condition.getCode());
        code.append(") goto ");
        code.append(bodyLabel);
        code.append(END_STMT);

        return code.toString();
    }


    private String visitAssignStmt(JmmNode node, Void unused) {
        // code to compute self
        // statement has type of lhs
        var varName = node.get(JmmAttributes.ASSIGN_STMT.VAR);
        JmmType thisType = TypeUtils.with(table).getVarType(varName,node);
        String typeString = ollirTypes.toOllirType(thisType);
        var varCode = ollirTypes.sanitizeId(varName) + typeString;

        var code = new StringBuilder();

        if (node.getChildren().size() == 1) {
            var rhs = exprVisitor.visit(node.getChild(0));

            if (!types.isLocalOrParam(node.get("var"), node) && table.getField(varName).isPresent()) {
                code.append(rhs.getComputation());

                code.append("putfield");
                code.append(L_PARENTHESIS);

                code.append("this");
                code.append(COMMA);
                code.append(SPACE);

                code.append(varCode);
                code.append(COMMA);
                code.append(SPACE);

                code.append(rhs.getCode());
                code.append(R_PARENTHESIS);

                code.append(".V");
                code.append(END_STMT);

            } else {
                // code to compute the children
                code.append(rhs.getComputation());

                code.append(varCode);
                code.append(SPACE);

                code.append(ASSIGN);
                code.append(typeString);
                code.append(SPACE);

                code.append(rhs.getCode());

                code.append(END_STMT);
            }
        }
        else {

            var children = node.getChildren();
            var rhs = exprVisitor.visit(children.get(children.size() - 1));
            code.append(rhs.getComputation());

            String currentRef;
            JmmType currentType = thisType;

            if (!types.isLocalOrParam(varName, node) && table.getField(varName).isPresent()) {
                String typeStr = ollirTypes.toOllirType(thisType);
                String temp = ollirTypes.nextTemp() + typeStr;

                code.append(temp)
                        .append(" :=")
                        .append(typeStr)
                        .append(" getfield(this.")
                        .append(table.getClassName())
                        .append(COMMA)
                        .append(SPACE)
                        .append(varCode)
                        .append(R_PARENTHESIS)
                        .append(typeStr)
                        .append(END_STMT);

                currentRef = temp;
            } else {
                currentRef = varCode;
            }

            var indexes = children.subList(0, children.size() - 1);

            for (int i = 0; i < indexes.size() - 1; i++) {

                var idx = exprVisitor.visit(indexes.get(i));

                code.append(idx.getComputation());

                currentType = currentType.asArray().itemType();

                String currentTypeString =
                        ollirTypes.toOllirType(currentType);

                String temp =
                        ollirTypes.nextTemp()
                                + currentTypeString;

                code.append(temp)
                        .append(" :=")
                        .append(currentTypeString)
                        .append(" ")
                        .append(currentRef)
                        .append("[")
                        .append(idx.getCode())
                        .append("]")
                        .append(currentTypeString)
                        .append(END_STMT);

                currentRef = temp;
            }

            var lastIndex =
                    exprVisitor.visit(indexes.get(indexes.size() - 1));

            code.append(lastIndex.getComputation());

            JmmType finalType = currentType.asArray().itemType();
            String finalTypeString = ollirTypes.toOllirType(finalType);

            code.append(currentRef)
                    .append("[")
                    .append(lastIndex.getCode())
                    .append("]")
                    .append(finalTypeString)
                    .append(SPACE)
                    .append(ASSIGN)
                    .append(finalTypeString)
                    .append(SPACE)
                    .append(rhs.getCode())
                    .append(END_STMT);
        }

        return code.toString();
    }

    private String visitReturn(JmmNode node, Void unused) {

        JmmType retType = currentMethod.returnType();
        StringBuilder code = new StringBuilder();

        if (node.getChildren().isEmpty()) {
            code.append("ret");
            code.append(ollirTypes.toOllirType(retType));
            code.append(END_STMT);
            return code.toString();
        }

        var expr = exprVisitor.visit(node.getChild(0));


        code.append(expr.getComputation());
        code.append("ret");
        code.append(ollirTypes.toOllirType(retType));
        code.append(SPACE);

        code.append(expr.getCode());

        code.append(END_STMT);

        return code.toString();
    }

    private String visitMethodDecl(JmmNode node, Void unused) {

        currentMethod = table.getMethod(TypeUtils.with(table).getMethodDeclSignature(node)).orElseThrow();

        StringBuilder code = new StringBuilder(".method ");

        if (node.hasAttribute("visibility")) {
            var visibility = node.get("visibility");

            if (visibility.equals("public")) {
                code.append("public ");
            } else if (visibility.equals("private")) {
                code.append("private ");
            } else if (visibility.equals("protected")) {
                code.append("protected ");
            }
        }

        if (node.getObject("isStatic", Boolean.class)) {
            code.append("static ");
        }

        // name
        var name = ollirTypes.sanitizeId(node.get("name"));
        code.append(name);

        // params
        var paramsCode = visit(node.getChild(1));
        code.append("(" + paramsCode + ")");

        // type
        var retType = ollirTypes.toOllirType(currentMethod.returnType());//table.getReturnType(node.get("name")));
        code.append(retType);
        code.append(L_BRACKET);

        var stmts = node.getChildren(STMT);
        if (!stmts.isEmpty()) {
            // rest of its children stmts
            var stmtsCode = stmts.stream().map(this::visit).collect(Collectors.joining("\n   ", "   ", ""));
            code.append(stmtsCode);
        }

        if (currentMethod.returnType() == JmmPrimitiveType.VOID && node.getChildren(RETURN_STMT).isEmpty()) {
            code.append("\nret.V;\n");
        }

        code.append(R_BRACKET);
        code.append(NL);

        currentMethod = null;

        return code.toString();
    }

    private String visitClass(JmmNode node, Void unused) {

        StringBuilder code = new StringBuilder();

        code.append(NL);
        code.append(table.getClassName());

        if (table.getSuper() != null) {
            code.append(" extends ");
            code.append(table.getSuper());
        }

        code.append(L_BRACKET);
        code.append(NL);
        code.append(NL);

        for (var field : table.getFields()){
            var fieldName = field.name();
            var fieldType = ollirTypes.toOllirType(field.type());

            code.append(".field");
            code.append(SPACE);

            code.append("public");
            code.append(SPACE);

            code.append(fieldName);
            code.append(fieldType);
            code.append(END_STMT);
        }

        code.append(buildConstructor(node));
        code.append(NL);

        for (var child : node.getChildren(METHOD_DECL)) {
            var result = visit(child);
            code.append(result);
        }

        code.append(R_BRACKET);

        return code.toString();
    }

    private String buildConstructor(JmmNode classNode) {
        var superClass = table.getSuper() != null ? table.getSuper() : "Object";
        var code = new StringBuilder();

        for (var varDecl : classNode.getChildren(VAR_DECL)) {
            if (!varDecl.getChildren(EXPR).isEmpty()) {
                var varDeclExpr = exprVisitor.visit(varDecl.getChildren(EXPR).getFirst());

                var varName = varDecl.get("name");
                JmmType thisType = TypeUtils.convertType(varDecl.getObject("typeNode", JmmNode.class));
                String typeString = ollirTypes.toOllirType(thisType);
                var varCode = ollirTypes.sanitizeId(varName) + typeString;

                code.append(varDeclExpr.getComputation());
                code.append("putfield(this.");
                code.append(table.getClassName());
                code.append(COMMA);
                code.append(SPACE);
                code.append(varCode);
                code.append(COMMA);
                code.append(SPACE);
                code.append(varDeclExpr.getCode());
                code.append(").V;");
            }
        }

        return """
                .construct "<init>"().V {
                    invokespecial(this.%s, "<init>").V;
                    %s
                }
                """.formatted(superClass, code.toString());
    }

    private String visitProgram(JmmNode node, Void unused) {

        StringBuilder code = new StringBuilder();

        node.getChildren().stream().map(this::visit).forEach(code::append);

        return code.toString();
    }

    private String visitBlockStmt(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();

        node.getChildren().stream().map(this::visit).forEach(code::append);

        return code.toString();
    }

    private String buildForLoop(OllirExprResult condition, String body, String update,
                                String beginLabel, String bodyLabel, String endLabel) {
        var code = new StringBuilder();

        code.append(beginLabel);
        code.append(":\n");

        code.append(condition.getComputation());
        code.append("if (");
        code.append(condition.getCode());
        code.append(") goto ");
        code.append(bodyLabel);
        code.append(END_STMT);

        code.append("goto ");
        code.append(endLabel);
        code.append(END_STMT);

        code.append(bodyLabel);
        code.append(":\n");
        code.append(body);

        code.append(update);

        code.append("goto ");
        code.append(beginLabel);
        code.append(END_STMT);
        code.append(endLabel);
        code.append(":\n");


        return code.toString();
    }

    /**
     * Default visitor. Visits every child node and return an empty string.
     *
     * @param node
     * @param unused
     * @return
     */
    private String defaultVisit(JmmNode node, Void unused) {

        for (var child : node.getChildren()) {
            visit(child);
        }

        return "";
    }
}
