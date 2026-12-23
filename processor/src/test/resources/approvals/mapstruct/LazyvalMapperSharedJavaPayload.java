package test;

import scenarios.shared.Points;

import javax.annotation.processing.Generated;

@Generated("com.qualityminds.lazyval.processor.internal.codegen.MapstructGenerator")
public interface LazyvalMapper {
  static Integer mapPointsToInteger(Points type) {
    if(type == null) {
      return null;
    }
    return type.getValue();
  }

  static Points mapIntegerToPoints(Integer value) {
    if(value == null) {
      return null;
    }
    return Points.of(value);
  }
}
