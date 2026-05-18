package pt.up.fe.comp2026.analysis;

import pt.up.fe.comp.jmm.analysis.table.MethodSymbol;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

public class UndeclaredVariable extends AnalysisVisitor {
    private MethodSymbol currentMethod;

    @Override
    public void buildVisitor() {
        addVisit(JmmKind.METHOD_DECL, this::visitMethodDecl);
        addVisit(JmmKind.VAR_REF_EXPR, this::visitVarRefExpr);
        addVisit(JmmKind.ACCESS_OBJECT, this::visitAccess);
    }

    private Void visitMethodDecl(JmmNode method, SymbolTable table) {
        var signature = TypeUtils.with(table).getMethodDeclSignature(method);

        for (var param : signature.parameters()) {
            if (param.equals(TypeUtils.voidType())) {
                addReport(newError(method, "Method signature has one or more variables of Type VOID"));
            }
        }

        currentMethod = table.getMethod(signature).orElseThrow();
        return null;
    }

    private Void visitVarRefExpr(JmmNode varRefExpr, SymbolTable table) {
        var varRefName = varRefExpr.get("name");

        if(varRefName.equals(table.getSuperFullyQualifiedName())) return null;
        if(varRefName.equals(table.getClassName())) return null;

        if (currentMethod.getParameter(varRefName).isPresent())
            return null;

        if (currentMethod.getLocalVariable(varRefName).isPresent())
            return null;

        if (table.getField(varRefName).isPresent())
            return null;

        if (table.getImportedFullyQualifiedName(varRefName).isPresent())
            return null;

        var message = String.format("Variable %s does no exist.", varRefName);
        addReport(newError(varRefExpr, message));
        return null;
    }

    private Void visitAccess(JmmNode accessExpr, SymbolTable table) {
        var varName = accessExpr.get("name");

        if (!accessExpr.getChildren(JmmKind.THIS).isEmpty() && table.getField(varName).isPresent())
            return null;

        var message = String.format("Variable %s does no exist.", varName);
        addReport(newError(accessExpr, message));
        return null;
    }
}
