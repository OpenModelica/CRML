/**
 * Validation rules for user-defined types and units: the parameters of a
 * {@code Type} ({@code SIUnit}, {@code userUnit}, {@code rate}, {@code offset},
 * {@code u}) and their values, its parent, and the aliases written after
 * {@code alias}, after values ({@code 3 [bar]}) and after {@code is external}.
 *
 * <p>The grammar is lenient for these on purpose (any parameter name, any
 * expression, optional brackets), so that the problems are reported here,
 * by name, rather than as syntax errors.
 */
package org.openmodelica.crml.language.validation.rules.types;
