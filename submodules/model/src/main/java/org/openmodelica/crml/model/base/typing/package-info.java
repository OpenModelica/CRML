/**
 * Type inference for CRML values: the derived features {@code inferredType},
 * {@code inferredSize} and {@code inferredUnit} of {@code Value},
 * {@code valueType} of {@code TypeReference} and {@code declaredType} of
 * {@code Variable} in {@code crml.xcore} are computed by
 * {@link org.openmodelica.crml.model.base.typing.TypeInference},
 * {@link org.openmodelica.crml.model.base.typing.SizeInference} and
 * {@link org.openmodelica.crml.model.base.typing.UnitInference}, whose result
 * is a {@link org.openmodelica.crml.model.base.typing.Unit}.
 *
 * <p>A type is a {@link org.openmodelica.crml.model.base.typing.ValueType}: a
 * {@link org.openmodelica.crml.model.base.typing.BaseType} and a
 * {@link org.openmodelica.crml.model.base.typing.Multiplicity}, or
 * {@code UNKNOWN}. It is plain Java, not an EMF object, so it never takes part
 * in containment. The size of a set is not part of its type.
 *
 * <p>Inference is pure: it computes from the stored features of the current
 * model on every call, keeps no state between calls, and reports nothing, as
 * derived features must (see {@code crml.xcore}). Errors and incompatibilities are the validator's, which can
 * reuse the operator rules of
 * {@link org.openmodelica.crml.model.base.typing.operators}.
 */
package org.openmodelica.crml.model.base.typing;
