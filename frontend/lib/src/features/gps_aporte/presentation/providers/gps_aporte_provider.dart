import 'package:flutter/foundation.dart';

import '../../domain/entities/gps_simulation.dart';
import '../../domain/repositories/gps_repository.dart';
import '../../domain/services/contribution_amount_parser.dart';

enum GpsAporteStatus { initial, loading, loaded, error }

enum GpsAporteErrorKind { noPreferences, validation, generic }

class GpsAporteProvider extends ChangeNotifier {
  GpsAporteProvider({
    required this.repository,
    ContributionAmountInputPort? amountInput,
  }) : amountInput = amountInput ?? ManualContributionAmountInput() {
    this.amountInput.addListener(_onAmountChanged);
  }

  final GpsRepository repository;
  final ContributionAmountInputPort amountInput;

  GpsAporteStatus _status = GpsAporteStatus.initial;
  GpsSimulation? _simulation;
  String? _errorMessage;
  GpsAporteErrorKind? _errorKind;
  String? _announcement;
  int _announcementVersion = 0;
  int _generation = 0;
  bool _disposed = false;

  GpsAporteStatus get status => _status;
  GpsSimulation? get simulation => _simulation;
  String? get errorMessage => _errorMessage;
  GpsAporteErrorKind? get errorKind => _errorKind;
  String? get announcement => _announcement;
  int get announcementVersion => _announcementVersion;

  bool get canSimulate =>
      _status != GpsAporteStatus.loading &&
      ContributionAmountParser.isValid(amountInput.amount);

  void _onAmountChanged() {
    final stale =
        _status == GpsAporteStatus.error ||
        (_status == GpsAporteStatus.loaded &&
            amountInput.amount != _simulation?.contributionAmount);
    if (stale) {
      _generation++;
      _status = GpsAporteStatus.initial;
      _simulation = null;
      _errorMessage = null;
      _errorKind = null;
    }
    _safeNotify();
  }

  Future<void> simulate() async {
    final amount = amountInput.amount;
    if (!ContributionAmountParser.isValid(amount) || _status == GpsAporteStatus.loading) {
      return;
    }
    final generation = ++_generation;
    _status = GpsAporteStatus.loading;
    _errorMessage = null;
    _errorKind = null;
    _safeNotify();
    try {
      final result = await repository.simulate(amount!);
      if (_disposed || generation != _generation) return;
      _simulation = result;
      _status = GpsAporteStatus.loaded;
      _announce(
        result.upgradeRequired
            ? 'Simulação concluída. Resumo por classe de ativos disponível.'
            : result.lines.isEmpty
            ? 'Simulação concluída. Nenhuma alocação possível.'
            : 'Simulação concluída. ${result.lines.length} ativos na distribuição.',
      );
    } on GpsSimulationException catch (e, stackTrace) {
      if (_disposed || generation != _generation) return;
      debugPrint('[GpsAporteProvider] ERROR on simulate: $e\n$stackTrace');
      _fail(
        e,
        switch (e) {
          GpsNoPreferencesException() => GpsAporteErrorKind.noPreferences,
          GpsValidationException() => GpsAporteErrorKind.validation,
          GpsRequestException() => GpsAporteErrorKind.generic,
        },
      );
    } catch (e, stackTrace) {
      if (_disposed || generation != _generation) return;
      debugPrint('[GpsAporteProvider] ERROR unexpected on simulate: $e\n$stackTrace');
      _fail(const GpsRequestException(), GpsAporteErrorKind.generic);
    }
    _safeNotify();
  }

  void _fail(GpsSimulationException e, GpsAporteErrorKind kind) {
    _status = GpsAporteStatus.error;
    _errorKind = kind;
    _errorMessage = e.message;
    _announce('Falha na simulação. ${e.message}');
  }

  void _announce(String message) {
    _announcement = message;
    _announcementVersion++;
  }

  /// Limpa todo o estado (logout / troca de usuário). Nada é persistido.
  /// Descarta o resultado exibido mantendo o valor digitado (ex.: após a
  /// quarentena de um ativo ser encerrada e a simulação ficar desatualizada).
  void invalidateSimulation() {
    if (_status == GpsAporteStatus.initial) return;
    _generation++;
    _status = GpsAporteStatus.initial;
    _simulation = null;
    _errorMessage = null;
    _errorKind = null;
    _safeNotify();
  }

  void reset() {
    _generation++;
    _status = GpsAporteStatus.initial;
    _simulation = null;
    _errorMessage = null;
    _errorKind = null;
    _announcement = null;
    amountInput.setAmount(null);
    _safeNotify();
  }

  void _safeNotify() {
    if (!_disposed) notifyListeners();
  }

  @override
  void dispose() {
    _disposed = true;
    amountInput.removeListener(_onAmountChanged);
    super.dispose();
  }
}
