package sdmxdl.desktop.panels;

import static j2html.TagCreator.*;
import static org.kordamp.ikonli.materialdesign.MaterialDesign.*;

import ec.util.various.swing.JCommand;
import internal.sdmxdl.desktop.util.*;
import j2html.tags.DomContent;
import j2html.tags.Text;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.io.IOException;
import java.net.URL;
import java.util.Collections;
import java.util.concurrent.ExecutionException;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableModel;
import nbbrd.io.picocsv.Picocsv;
import sdmxdl.DataRepository;
import sdmxdl.Dimension;
import sdmxdl.MetaSet;
import sdmxdl.desktop.*;
import sdmxdl.web.WebSource;

public enum DataSetRefRenderer implements Renderer<DataSetRef> {
    INSTANCE;

    @Override
    public String toText(DataSetRef value, Runnable onUpdate) {
        MetaSet metaSet = Sdmxdl.INSTANCE.getMetaSetAsyncSupport().getOrNull(value.getDataSourceRef(), onUpdate);
        return metaSet != null
                ? getDimension(value, metaSet).getCodes().get(value.getKey().get(value.getDimensionIndex()))
                : getKeyText(value);
    }

    @Override
    public Icon toIcon(DataSetRef value, Runnable onUpdate) {
        return value.getKey().isSeries()
                ? Ikons.of(
                        MDI_CHART_LINE,
                        16,
                        WebSourceRenderer.getColor(value.getDataSourceRef()
                                .toWebSource(Sdmxdl.INSTANCE.getSdmxManager())
                                .getConfidentiality()))
                : null;
        // UIManager.getIcon(expanded ? "Tree.openIcon" : "Tree.closedIcon")
    }

    @Override
    public String toTooltip(DataSetRef value, Runnable onUpdate) {
        MetaSet metaSet = Sdmxdl.INSTANCE.getMetaSetAsyncSupport().getOrNull(value.getDataSourceRef(), onUpdate);
        return html(table(
                        tr(th("Key:").withStyle("text-align:right"), td(getKeyText(value))),
                        tr(th("Dimension:").withStyle("text-align:right"), td(htmlDimension(value, metaSet)))))
                .render();
    }

    @Override
    public String toHeaderText(DataSetRef value, Runnable onUpdate) {
        return value.getDataSourceRef().toFlowRef().getId() + "/" + value.getKey();
    }

    @Override
    public Icon toHeaderIcon(DataSetRef value, Runnable onUpdate) {
        return Sdmxdl.INSTANCE.getIconSupport().getIcon(value.getDataSourceRef(), 16, onUpdate);
    }

    @Override
    public JDocument<DataSetRef> toView(MainComponent main, DataSetRef value) {
        JDocument<DataSetRef> result = new JDocument<>();
        result.setModel(value);
        XLabel loading = new XLabel();
        loading.setText("<html><center><b>Loading</b><br>" + toHeaderText(value, null));
        result.addComponent("...", loading);

        result.addToolBarItem(new ButtonBuilder()
                .action(BrowseCommand.ofURL(DataSetRefRenderer::getWebsite)
                        .toAction(result)
                        .withWeakPropertyChangeListener(result, JDocument.MODEL_PROPERTY))
                .ikon(MDI_WEB)
                .toolTipText("Open web site")
                .build());

        result.addToolBarItem(new ButtonBuilder()
                .action(JCommand.<JDocument<DataSetRef>>of(x -> {
                            SingleSeries singleSeries = (SingleSeries) x.getClientProperty("singleSeries");
                            String csv = getCsvTestingLine(singleSeries);
                            Toolkit.getDefaultToolkit()
                                    .getSystemClipboard()
                                    .setContents(new StringSelection(csv), null);
                        })
                        .toAction(result)
                        .withWeakPropertyChangeListener(result, JDocument.MODEL_PROPERTY))
                .ikon(MDI_EXPORT)
                .toolTipText("Export")
                .build());

        result.addToolBarItem(new ButtonBuilder()
                .action(NoOpCommand.INSTANCE.toAction(result))
                .ikon(MDI_REFRESH)
                .toolTipText("Refresh")
                .build());

        new SwingWorker<SingleSeries, Void>() {
            @Override
            protected SingleSeries doInBackground() throws Exception {
                return SingleSeries.load(
                        Sdmxdl.INSTANCE.getSdmxManager(),
                        value,
                        WebSourceRenderer.getColor(value.getDataSourceRef()
                                .toWebSource(Sdmxdl.INSTANCE.getSdmxManager())
                                .getConfidentiality()));
            }

            @Override
            protected void done() {
                result.clearComponents();
                try {
                    SingleSeries singleSeries = get();
                    DataPanel dataPanel = new DataPanel();
                    dataPanel.setModel(singleSeries);
                    result.addComponent("Data", dataPanel);
                    MetaPanel metaPanel = new MetaPanel();
                    metaPanel.setModel(singleSeries);
                    result.addComponent("Meta", metaPanel);
                    JTable idTable = new JTable();
                    idTable.setModel(asIdTableModel(value, singleSeries));
                    result.addComponent("ID", idTable);
                    JValueAsText<DataRepository> dsdTextArea = new JValueAsText<>(
                            persistence -> persistence.getDataRepositoryFormat(Collections.emptyMap()));
                    dsdTextArea.setModel(DataRepository.builder()
                            .structure(singleSeries.getDsd())
                            .build());
                    result.addComponent("DSD", dsdTextArea);
                    result.putClientProperty("singleSeries", singleSeries);
                } catch (InterruptedException | ExecutionException ex) {
                    ExceptionPanel exceptionPanel = new ExceptionPanel();
                    exceptionPanel.setException(ex.getCause());
                    result.addComponent("ERROR", exceptionPanel);
                }
            }
        }.execute();

        return result;
    }

    private TableModel asIdTableModel(DataSetRef ref, SingleSeries item) {
        DefaultTableModel result = new DefaultTableModel();
        result.addColumn("Name");
        result.addColumn("Value");
        result.addRow(new Object[] {"Source", ref.getDataSourceRef().getSource()});
        result.addRow(new Object[] {"Database", ref.getDataSourceRef().getDatabase()});
        result.addRow(new Object[] {"Flow", ref.getDataSourceRef().getFlow()});
        result.addRow(new Object[] {"Key", item.getSeries().getKey()});
        result.addRow(new Object[] {"Languages", ref.getDataSourceRef().getLanguages()});
        result.addRow(new Object[] {
            "Dimensions", ref.getDataSourceRef().getDimensions().toString()
        });
        return result;
    }

    private static URL getWebsite(JDocument<DataSetRef> c) {
        DataSetRef model = c.getModel();
        if (model == null) return null;
        WebSource source = model.getDataSourceRef().toWebSource(Sdmxdl.INSTANCE.getSdmxManager());
        if (source == null) return null;
        return source.getWebsite();
    }

    private static Dimension getDimension(DataSetRef ref, MetaSet metaSet) {
        return metaSet.getStructure().getDimensions().get(ref.getDimensionIndex());
    }

    private static String getKeyText(DataSetRef ref) {
        return ref.getKey().toString();
    }

    private static DomContent htmlDimension(DataSetRef ref, MetaSet metaSet) {
        return metaSet != null ? htmlDimension(getDimension(ref, metaSet)) : htmlDimension(ref);
    }

    private static DomContent htmlDimension(Dimension dimension) {
        return each(text(dimension.getId()), br(), text(dimension.getName()));
    }

    private static Text htmlDimension(DataSetRef ref) {
        return text(String.valueOf(ref.getDimensionIndex()));
    }

    private static String getCsvTestingLine(SingleSeries series) {
        try {
            return Picocsv.Formatter.<SingleSeries>of((value, writer) -> {
                        writer.writeField(value.getRef().getDataSourceRef().getSource());
                        writer.writeField(value.getRef().getDataSourceRef().getFlow());
                        writer.writeField(value.getRef().getKey().toString());
                        writer.writeField(String.valueOf(value.getFlows().size()));
                        writer.writeField(
                                String.valueOf(value.getDsd().getDimensions().size()));
                        writer.writeField("1");
                        writer.writeField(
                                String.valueOf(value.getSeries().getObs().size()));
                        writer.writeField("");
                    })
                    .formatToString(series);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
