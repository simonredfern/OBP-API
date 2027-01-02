package com.openbankproject.commons.util

import org.json4s.{Formats, JValue, jvalue2extractable}
import org.json4s.native.Serialization

import scala.reflect.{ClassTag, ManifestFactory}

/**
 * json4s's extract and read need a Manifest, and Scala 3 has deprecated making one at each call. These take a ClassTag instead and build the Manifest from the class. Use extractAs and readAs for a class with no type parameters. For a list of such a class, use extractListAs and readListAs, which build the Manifest of the list from the Manifest of its elements.
 */
object ClassTagExtraction {

  private def manifestOf[T](classTag: ClassTag[T]): Manifest[T] = ManifestFactory.classType[T](classTag.runtimeClass)

  private def listManifestOf[T](classTag: ClassTag[T]): Manifest[List[T]] = ManifestFactory.classType[List[T]](classOf[List[T]], manifestOf(classTag))

  extension (jValue: JValue) {
    def extractAs[T](implicit formats: Formats, classTag: ClassTag[T]): T = jValue.extract(formats, manifestOf(classTag))

    def extractOptAs[T](implicit formats: Formats, classTag: ClassTag[T]): Option[T] = jValue.extractOpt(formats, manifestOf(classTag))

    def extractOrElseAs[T](default: => T)(implicit formats: Formats, classTag: ClassTag[T]): T = jValue.extractOrElse(default)(formats, manifestOf(classTag))

    def extractListAs[T](implicit formats: Formats, classTag: ClassTag[T]): List[T] = jValue.extract(formats, listManifestOf(classTag))

    def extractOptListAs[T](implicit formats: Formats, classTag: ClassTag[T]): Option[List[T]] = jValue.extractOpt(formats, listManifestOf(classTag))
  }

  def readAs[T](json: String)(implicit formats: Formats, classTag: ClassTag[T]): T = Serialization.read(json)(formats, manifestOf(classTag))

  def readListAs[T](json: String)(implicit formats: Formats, classTag: ClassTag[T]): List[T] = Serialization.read(json)(formats, listManifestOf(classTag))
}
