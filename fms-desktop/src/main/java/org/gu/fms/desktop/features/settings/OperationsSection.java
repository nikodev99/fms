package org.gu.fms.desktop.features.settings;

import jakarta.inject.Inject;
import org.gu.fms.desktop.platform.ui.crud.CrudContext;
import org.gu.fms.desktop.platform.ui.form.ChoiceInput;
import org.gu.fms.desktop.platform.ui.form.DateInput;
import org.gu.fms.desktop.platform.ui.form.Form;
import org.gu.fms.desktop.platform.ui.section.FormSection;
import org.gu.fms.domain.finance.ClosingFrequency;
import org.gu.fms.domain.finance.OperationsSettings;

import java.time.LocalDate;

/**
 * Paramètres › Général › Démarrage et clôtures : date de démarrage de l'application (premier jour enregistré) et
 * fréquence des clôtures de caisse.
 */
public final class OperationsSection extends FormSection<OperationsSettings> {

    private final OperationsService service;
    private DateInput startDate;
    private ChoiceInput<ClosingFrequency> frequency;
    private volatile boolean locked;
    private volatile LocalDate firstRecord;

    @Inject
    public OperationsSection(CrudContext ui, OperationsService service) {
        super(ui);
        this.service = service;
    }

    @Override
    protected String title() {
        return messages.get("settings.operations");
    }

    @Override
    protected String description() {
        return messages.get("operations.description");
    }

    @Override
    protected Form buildForm() {
        Form form = ui.forms().create();
        form.section(messages.get("operations.section.start"));
        startDate = form.date("startDate", messages.get("operations.startDate")).required().span(2);
        form.section(messages.get("operations.section.closing"));
        frequency = form.choice("frequency", messages.get("operations.frequency"), ClosingFrequency.class).required()
                .span(2).help(messages.get("operations.frequency.help"));
        return form;
    }

    @Override
    protected OperationsSettings load() {
        locked = service.startLocked();
        firstRecord = service.firstRecordDate();
        return service.load();
    }

    @Override
    protected void fill(OperationsSettings s) {
        startDate.setValue(s.startDate());
        startDate.readOnly(locked && s.startDate() != null);
        startDate.help(locked && s.startDate() != null ? messages.get("operations.startDate.locked")
                : firstRecord != null ? messages.get("operations.startDate.helpRecords", ui.formats().date(firstRecord))
                : messages.get("operations.startDate.help"));
        frequency.setValue(s.frequency());
    }

    @Override
    protected OperationsSettings collect() {
        return new OperationsSettings(startDate.getValue(), frequency.getValue());
    }

    @Override
    protected void save(OperationsSettings s) {
        service.save(s);
    }

    @Override
    protected String savedMessage() {
        return messages.get("operations.saved");
    }
}
