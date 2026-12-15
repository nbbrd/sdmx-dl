package sdmxdl.desktop;

import java.awt.*;
import java.beans.PropertyChangeEvent;
import java.util.function.Function;
import javax.swing.*;
import lombok.Getter;
import lombok.NonNull;
import sdmxdl.HasPersistence;
import sdmxdl.ext.FileFormat;
import sdmxdl.ext.Persistence;

public final class JValueAsText<T extends HasPersistence> extends JComponent {

    public static final String MODEL_PROPERTY = "model";

    @Getter
    private T model = null;

    public void setModel(T model) {
        firePropertyChange(MODEL_PROPERTY, this.model, this.model = model);
    }

    private final JTextArea textArea = new JTextArea();

    private final Function<? super Persistence, ? extends FileFormat<T>> formatOf;

    public JValueAsText(@NonNull Function<? super Persistence, ? extends FileFormat<T>> formatOf) {
        this.formatOf = formatOf;
        initComponents();
    }

    private void initComponents() {
        textArea.setEditable(false);

        setLayout(new BorderLayout());
        add(new JScrollPane(textArea), BorderLayout.CENTER);

        addPropertyChangeListener(MODEL_PROPERTY, this::onModelChange);
    }

    private void onModelChange(PropertyChangeEvent evt) {
        updateText();
    }

    private void updateText() {
        textArea.setText(getValueAsText());
        textArea.setCaretPosition(0);
    }

    private String getValueAsText() {
        return model != null ? Sdmxdl.INSTANCE.formatAsJson(formatOf, model) : "No structure";
    }
}
