package org.openmodelica.crml.testresources;

import static j2html.TagCreator.each;
import static j2html.TagCreator.table;
import static j2html.TagCreator.td;
import static j2html.TagCreator.th;
import static j2html.TagCreator.tr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.openmodelica.crml.testutil.CustomHtmlReporter;

/** A table in the report, collapsed if it is long. */
final class Table implements CustomHtmlReporter {

    private static final int LONG = 10;

    private final List<String> header;
    private final List<List<String>> rows = new ArrayList<>();

    Table(String... header) {
        this.header = Arrays.asList(header);
    }

    Table row(Object... cells) {
        List<String> row = new ArrayList<>();
        for (Object cell : cells) {
            row.add(String.valueOf(cell));
        }
        rows.add(row);
        return this;
    }

    boolean isEmpty() {
        return rows.isEmpty();
    }

    @Override
    public Object report() {
        return table(
            tr(each(header, cell -> th(cell))),
            each(rows, row -> tr(each(row, cell -> td(cell))))
        ).withStyle("border-collapse: collapse").withClass("table table-sm");
    }

    @Override
    public boolean collapsible() {
        return rows.size() > LONG;
    }

    @Override
    public String summary() {
        return rows.size() + " rows";
    }
}
