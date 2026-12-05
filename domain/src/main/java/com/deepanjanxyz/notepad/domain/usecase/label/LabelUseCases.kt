package com.deepanjanxyz.notepad.domain.usecase.label

data class LabelUseCases(
    val getLabels: GetLabelsUseCase,
    val getLabelDetails: GetLabelDetailsUseCase,
    val addLabel: AddLabelUseCase,
    val renameLabel: RenameLabelUseCase,
    val updateLabel: UpdateLabelUseCase,
    val deleteLabel: DeleteLabelUseCase
)
