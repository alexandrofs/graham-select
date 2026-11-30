import 'package:flutter/foundation.dart';

import '../../domain/entities/market_quarantine.dart';
import '../../domain/repositories/market_quarantine_repository.dart';

enum MarketQuarantineStatus { initial, loading, loaded, error }

class MarketQuarantineProvider extends ChangeNotifier {
  MarketQuarantineProvider({required this.repository});

  final MarketQuarantineRepository repository;

  MarketQuarantineStatus _status = MarketQuarantineStatus.initial;
  List<MarketQuarantine> _items = const <MarketQuarantine>[];
  final Set<String> _resuming = <String>{};
  String? _feedback;
  String? _announcement;
  int _announcementVersion = 0;
  int _generation = 0;
  bool _disposed = false;

  MarketQuarantineStatus get status => _status;
  List<MarketQuarantine> get items => _items;
  String? get feedback => _feedback;
  String? get announcement => _announcement;
  int get announcementVersion => _announcementVersion;

  bool isResuming(String ticker) => _resuming.contains(ticker);

  Future<void> load() async {
    if (_status == MarketQuarantineStatus.loading) return;
    final generation = ++_generation;
    _status = MarketQuarantineStatus.loading;
    _safeNotify();
    try {
      final result = await repository.listMine();
      if (generation != _generation) return;
      _items = List<MarketQuarantine>.unmodifiable(result);
      _status = MarketQuarantineStatus.loaded;
    } on MarketQuarantineException catch (e, stackTrace) {
      debugPrint('[MarketQuarantineProvider] ERROR loading quarantines: $e\n$stackTrace');
      if (generation != _generation) return;
      _status = MarketQuarantineStatus.error;
    }
    _safeNotify();
  }

  /// "Confirmar posição atual / Retomar cotação". Idempotente no backend.
  /// Retorna `true` quando o estado do ativo mudou (retomado ou já não estava
  /// em quarentena), para que quem chamou recarregue custódia e GPS.
  Future<bool> resume(String ticker) async {
    if (_resuming.contains(ticker)) return false;
    final generation = _generation;
    _resuming.add(ticker);
    _feedback = null;
    _safeNotify();
    try {
      await repository.overrideQuarantine(ticker);
      if (generation != _generation) return false;
      _items = List<MarketQuarantine>.unmodifiable(
        _items.where((q) => q.ticker != ticker),
      );
      _announce('Cotação de $ticker retomada.');
      _resuming.remove(ticker);
      _safeNotify();
      return true;
    } on MarketQuarantineException catch (e, stackTrace) {
      debugPrint('[MarketQuarantineProvider] ERROR resuming $ticker: $e\n$stackTrace');
      if (generation != _generation) return false;
      _resuming.remove(ticker);
      switch (e.failure) {
        case MarketQuarantineFailure.notFound:
          _items = List<MarketQuarantine>.unmodifiable(
            _items.where((q) => q.ticker != ticker),
          );
          _feedback = 'Este ativo não está mais em quarentena.';
          _safeNotify();
          return true;
        case MarketQuarantineFailure.forbidden:
          _feedback = 'Você não tem permissão para retomar a cotação de $ticker.';
          _safeNotify();
        case MarketQuarantineFailure.generic:
          _feedback = 'Não foi possível retomar a cotação. Tente novamente.';
          _safeNotify();
      }
      return false;
    }
  }

  void dismissFeedback() {
    if (_feedback == null) return;
    _feedback = null;
    _safeNotify();
  }

  void reset() {
    _generation++;
    _status = MarketQuarantineStatus.initial;
    _items = const <MarketQuarantine>[];
    _resuming.clear();
    _feedback = null;
    _announcement = null;
    _safeNotify();
  }

  void _announce(String message) {
    _announcement = message;
    _announcementVersion++;
  }

  void _safeNotify() {
    if (!_disposed) notifyListeners();
  }

  @override
  void dispose() {
    _disposed = true;
    super.dispose();
  }
}
