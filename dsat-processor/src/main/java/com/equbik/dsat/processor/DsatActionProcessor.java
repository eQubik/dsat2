package com.equbik.dsat.processor;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.NestingKind;
import javax.lang.model.element.TypeElement;
import javax.tools.Diagnostic;
import javax.tools.FileObject;
import javax.tools.StandardLocation;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public final class DsatActionProcessor extends AbstractProcessor {

    /*
     * DsatActionProcessor class is the annotation processor of decision 8.7: it writes
     * META-INF/services/com.equbik.dsat.api.Action with every class annotated with @DsatAction, so that the author of
     * an action never edits META-INF by hand. It works on names only (no dependency on dsat-api). A class that
     * ServiceLoader could not instantiate is a compile error here instead of a ServiceConfigurationError at run time:
     * it must be a public (static, when nested) non-abstract class with a public no-arg constructor that implements
     * Action. Entries already in the file (a hand-written one in src/main/resources, an earlier compilation) are kept.
     */

    static final String ANNOTATION = "com.equbik.dsat.api.DsatAction";
    static final String SERVICE = "com.equbik.dsat.api.Action";
    static final String SERVICE_FILE = "META-INF/services/" + SERVICE;

    private final Set<String> classes = new TreeSet<>();

    @Override
    public Set<String> getSupportedAnnotationTypes() {
        return Set.of(ANNOTATION);
    }

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
        TypeElement annotation = processingEnv.getElementUtils().getTypeElement(ANNOTATION);
        if (annotation != null) {
            for (Element element : round.getElementsAnnotatedWith(annotation)) {
                if (valid(element)) {
                    classes.add(processingEnv.getElementUtils().getBinaryName((TypeElement) element).toString());
                }
            }
        }
        if (round.processingOver() && !classes.isEmpty()) {
            write();
        }
        return false;
    }

    private boolean valid(Element element) {
        if (element.getKind() != ElementKind.CLASS) {
            error(element, "@DsatAction can only be put on a class");
            return false;
        }
        TypeElement type = (TypeElement) element;
        String name = type.getQualifiedName().toString();
        boolean valid = true;
        if (type.getModifiers().contains(Modifier.ABSTRACT)) {
            error(element, name + " is abstract: an action is registered as a service and must be instantiable");
            valid = false;
        }
        if (!type.getModifiers().contains(Modifier.PUBLIC)) {
            error(element, name + " must be public");
            valid = false;
        }
        if (type.getNestingKind() == NestingKind.MEMBER && !type.getModifiers().contains(Modifier.STATIC)) {
            error(element, name + " is an inner class: make it static");
            valid = false;
        } else if (type.getNestingKind() == NestingKind.LOCAL || type.getNestingKind() == NestingKind.ANONYMOUS) {
            error(element, name + " must be a top-level or a static nested class");
            valid = false;
        }
        if (!hasPublicNoArgConstructor(type)) {
            error(element, name + " needs a public constructor without parameters");
            valid = false;
        }
        TypeElement action = processingEnv.getElementUtils().getTypeElement(SERVICE);
        if (action != null && !processingEnv.getTypeUtils().isAssignable(
                processingEnv.getTypeUtils().erasure(type.asType()),
                processingEnv.getTypeUtils().erasure(action.asType()))) {
            error(element, name + " must implement " + SERVICE);
            valid = false;
        }
        return valid;
    }

    private static boolean hasPublicNoArgConstructor(TypeElement type) {
        boolean declared = false;
        for (Element member : type.getEnclosedElements()) {
            if (member.getKind() == ElementKind.CONSTRUCTOR) {
                declared = true;
                ExecutableElement constructor = (ExecutableElement) member;
                if (constructor.getParameters().isEmpty() && constructor.getModifiers().contains(Modifier.PUBLIC)) {
                    return true;
                }
            }
        }
        // no declared constructor: the implicit one has the access of the class
        return !declared && type.getModifiers().contains(Modifier.PUBLIC);
    }

    private void write() {
        Set<String> all = new TreeSet<>(classes);
        try {
            FileObject existing = processingEnv.getFiler().getResource(StandardLocation.CLASS_OUTPUT, "", SERVICE_FILE);
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(existing.openInputStream(), StandardCharsets.UTF_8))) {
                reader.lines().map(DsatActionProcessor::entry).filter(line -> !line.isEmpty()).forEach(all::add);
            }
        } catch (IOException e) {
            // no earlier file
        }
        try {
            FileObject file = processingEnv.getFiler().createResource(StandardLocation.CLASS_OUTPUT, "", SERVICE_FILE);
            try (Writer writer = new OutputStreamWriter(file.openOutputStream(), StandardCharsets.UTF_8)) {
                for (String name : all) {
                    writer.write(name);
                    writer.write('\n');
                }
            }
        } catch (IOException e) {
            processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, "Can't write " + SERVICE_FILE + ": " + e);
        }
    }

    private static String entry(String line) {
        int comment = line.indexOf('#');
        return (comment >= 0 ? line.substring(0, comment) : line).trim();
    }

    private void error(Element element, String message) {
        processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, message, element);
    }

}
