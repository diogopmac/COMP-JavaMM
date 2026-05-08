package pt.up.fe.comp2026.optimization;

import pt.up.fe.comp.jmm.ast.AJmmVisitor;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.JmmNodeImpl;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ConstantPropagationVisitor extends AJmmVisitor<Void, JmmNode> {
    private final Map<String, JmmNode> constants = new HashMap<>();
    boolean changed = false;

    @Override
    protected void buildVisitor(){
        addVisit(JmmKind.ASSIGN_STMT, this::visitAssignStmt);
        addVisit(JmmKind.VAR_REF_EXPR, this::visitVarRef);
        setDefaultVisit(this::visitDefault);
    }

    private JmmNode visitDefault(JmmNode node, Void unused) {
        for (int i = 0; i < node.getNumChildren(); i++) {
            var child = visit(node.getChild(i));
            node.setChild(child, i);
        }
        return node;
    }

    private JmmNode visitAssignStmt(JmmNode node, Void unused) {
        List<JmmNode> children = node.getChildren();

        if (children.size() == 1) {
            var rhs = visit(node.getChild(0));
            if (rhs != null) {
                if (JmmKind.INTEGER_LITERAL.check(rhs)) {
                    constants.put(node.get("var"), rhs);
                }
                node.setChild(rhs, 0);
            }
        }

        return node;
    }

    private JmmNode visitVarRef(JmmNode node, Void unused) {
        String name = node.get("name");

        if (constants.containsKey(name)) {
            var literalNode = constants.get(name);
            var cloned = literalNode.copy(JmmKind.INTEGER_LITERAL);
            changed = true;
            return cloned;
        }

        return node;
    }

}
