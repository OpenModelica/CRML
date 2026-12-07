package org.openmodelica.crml.model.base;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.emf.common.util.EList;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.emf.ecore.InternalEObject;
import org.eclipse.emf.ecore.util.EcoreEList;
import org.openmodelica.crml.model.metamodel.CRMLPackage;
import org.openmodelica.crml.model.metamodel.CustomOperator;
import org.openmodelica.crml.model.metamodel.Keyword;
import org.openmodelica.crml.model.metamodel.OperatorHeaderElement;
import org.openmodelica.crml.model.metamodel.Variable;

/**
 * The implementation of the operator operations and derived features of
 * {@code crml.xcore} that are more than a line, which call these methods.
 */
public final class OperatorSupport {

    private OperatorSupport() {
    }

    /**
     * {@link CustomOperator#getKeywords()}: the keywords of the header, in
     * order. An unmodifiable list of the {@code keywords} feature of
     * {@code operator}, as EMF expects of a derived reference.
     */
    public static EList<Keyword> keywords(CustomOperator operator) {
        return headerElements(operator, Keyword.class, CRMLPackage.Literals.CUSTOM_OPERATOR__KEYWORDS);
    }

    /**
     * {@link CustomOperator#getVariables()}: the variables of the header, in
     * order. An unmodifiable list of the {@code variables} feature of
     * {@code operator}, as EMF expects of a derived reference.
     */
    public static EList<Variable> variables(CustomOperator operator) {
        return headerElements(operator, Variable.class, CRMLPackage.Literals.CUSTOM_OPERATOR__VARIABLES);
    }

    /** {@link CustomOperator#getArity()}: the number of variables of the header. */
    public static int arity(CustomOperator operator) {
        int arity = 0;
        for (OperatorHeaderElement element : operator.getHeader()) {
            if (element instanceof Variable) {
                arity++;
            }
        }
        return arity;
    }

    private static <T extends OperatorHeaderElement> EList<T> headerElements(CustomOperator operator,
            java.lang.Class<T> kind, EStructuralFeature feature) {
        List<T> result = new ArrayList<>();
        for (OperatorHeaderElement element : operator.getHeader()) {
            if (kind.isInstance(element)) {
                result.add(kind.cast(element));
            }
        }
        return new EcoreEList.UnmodifiableEList<>((InternalEObject) operator, feature, result.size(),
            result.toArray());
    }

    /**
     * See {@link CustomOperator#getSignature()}: the header with each
     * keyword as written and each parameter as {@code _}, separated by
     * spaces, e.g. {@code _ 'and' _}.
     */
    // TODO: operator overloading. The CRML specification identifies an
    // operator by its typed signature (return type, words and parameter
    // types: T$w1$T1$w2$T2), so operators with the same words and different
    // parameter types are overloads. This signature leaves the types out, so
    // such operators are taken for the same one. Overloading needs type
    // inference to pick the overload at a call; until then it is not
    // supported.
    public static String signature(CustomOperator operator) {
        StringBuilder signature = new StringBuilder();
        for (OperatorHeaderElement element : operator.getHeader()) {
            if (signature.length() > 0) {
                signature.append(' ');
            }
            signature.append(element instanceof Keyword ? ((Keyword) element).getKeyword() : "_");
        }
        return signature.toString();
    }
}
